package com.mihaicrisan.busucluj.devtools

import android.content.Context
import android.content.SharedPreferences
import com.mihaicrisan.busucluj.data.SemanticVersion
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewDemo
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewFeed
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewTuning
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/** The persisted What's New knobs and the demo feeds behind them. Twin of iOS `DebugWhatsNewTuning`. */
object WhatsNewDebug {
    private const val PREFS = "debug.whatsNew"
    private const val KEY = "tuning"
    private val json = Json { ignoreUnknownKeys = true }

    private var prefs: SharedPreferences? = null
    private val _tuning = MutableStateFlow(WhatsNewTuning())
    val tuning: StateFlow<WhatsNewTuning> = _tuning.asStateFlow()

    fun install(context: Context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { stored ->
            _tuning.value = stored.getString(KEY, null)
                ?.let { runCatching { json.decodeFromString<WhatsNewTuning>(it) }.getOrNull() }
                ?: WhatsNewTuning()
        }
    }

    fun update(transform: (WhatsNewTuning) -> WhatsNewTuning) {
        val next = transform(_tuning.value)
        _tuning.value = next
        prefs?.edit()?.putString(KEY, json.encodeToString(next))?.apply()
    }

    fun reset() = update { WhatsNewTuning() }

    /** Sample releases dated relative to this build, from the 1.1 notes, so the rules treat them as real. */
    fun demoFeed(demo: WhatsNewDemo): WhatsNewFeed? {
        val current = SemanticVersion.current.toString()
        fun release(version: String, items: List<WhatsNewFeed.Item>) =
            WhatsNewFeed.Release(version, listOf("ios", "android"), hero = null, items = items)
        return when (demo) {
            WhatsNewDemo.OFF -> null
            WhatsNewDemo.ONE -> WhatsNewFeed(listOf(release(current, SampleItems.take(1))))
            WhatsNewDemo.THREE -> WhatsNewFeed(listOf(release(current, SampleItems.take(3))))
            WhatsNewDemo.FOUR -> WhatsNewFeed(listOf(release(current, SampleItems)))
            WhatsNewDemo.LONG -> WhatsNewFeed(listOf(release(current, LongItems)))
            WhatsNewDemo.SKIPPED -> WhatsNewFeed(
                listOf(release(current, SampleItems.take(2)), release(SemanticVersion.current.previousMinor, SampleItems.takeLast(2))),
            )
        }
    }
}

/** The minor release before this one, for demos and simulated updates. */
internal val SemanticVersion.previousMinor get() = "$major.${(minor - 1).coerceAtLeast(0)}.0"

private fun item(icon: String, title: Pair<String, String>, body: Pair<String, String>) = WhatsNewFeed.Item(
    icon,
    WhatsNewFeed.Localized(ro = title.first, en = title.second),
    WhatsNewFeed.Localized(ro = body.first, en = body.second),
)

private val SampleItems = listOf(
    item(
        "locate",
        "Harta te duce pe strada ta" to "The map takes you to your street",
        "Apeși localizarea și vezi autobuzele din jur, unul câte unul." to "Tap locate and see the buses around you, one by one.",
    ),
    item(
        "stop",
        "Stații mai mari" to "Bigger stops",
        "Mai ușor de atins pe hartă, cu degetul mare." to "Easier to tap on the map, even with your thumb.",
    ),
    item(
        "favorite",
        "Favoritele, lângă orar" to "Favourites next to the timetable",
        "Steaua stă acum chiar lângă titlul orarului." to "The star now sits right next to the timetable title.",
    ),
    item(
        "night",
        "Ecrane clare noaptea" to "Clear screens at night",
        "Îți spun când pleacă primul autobuz dimineața." to "Busu tells you when the first bus leaves in the morning.",
    ),
)

private val LongItems = listOf(
    item(
        "language",
        "Poți alege limba aplicației direct din Setări" to "Pick the app language right from Settings",
        "Româna sau engleza, fără să mai cauți prin setările telefonului, iar orarele și notificările te urmează imediat." to
            "Romanian or English, without digging through your phone’s settings, and timetables and notifications follow right away.",
    ),
    item(
        "timetable",
        "Orarele stau aliniate, chiar și la orele aglomerate" to "Timetables line up, even at the busiest hours",
        "Când o linie nu circulă într-o zi, îți spun în ce zile circulă, ca să nu mai ghicești." to
            "When a line doesn’t run on a given day, Busu tells you which days it does, so you don’t have to guess.",
    ),
    SampleItems[2],
)
