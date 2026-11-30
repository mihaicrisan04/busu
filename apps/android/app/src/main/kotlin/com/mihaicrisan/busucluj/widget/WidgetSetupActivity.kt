package com.mihaicrisan.busucluj.widget

import android.app.ActivityOptions
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.mihaicrisan.busucluj.BusuApplication
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.prefs.Appearance
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.feature.schedules.color
import com.mihaicrisan.busucluj.feature.search.MatchableRoute
import com.mihaicrisan.busucluj.feature.search.QueryBox
import com.mihaicrisan.busucluj.feature.search.RouteMatching
import com.mihaicrisan.busucluj.feature.search.StationMatching
import com.mihaicrisan.busucluj.feature.search.StationSearch
import com.mihaicrisan.busucluj.feature.settings.BackButton
import com.mihaicrisan.busucluj.feature.settings.SettingsRow
import com.mihaicrisan.busucluj.feature.settings.SettingsSegment
import com.mihaicrisan.busucluj.feature.settings.segmentShape
import com.mihaicrisan.busucluj.feature.status.OfflineStatus
import kotlinx.coroutines.launch

/**
 * Picks what a widget shows: the launcher opens it when a widget is added from
 * its picker (or reconfigured), the app when it pinned one ([afterPin]), and a
 * station widget with nothing picked opens it on tap. The line pickers list
 * favorites first, then every line; the station picker is the app's station
 * search. Twin of the iOS widget intents.
 */
class WidgetSetupActivity : AppCompatActivity() {
    private val graph get() = (application as BusuApplication).graph

    companion object {
        /**
         * Opens the setup for a widget the app pinned: the launcher places a pinned
         * widget without its configure step, and fills the new widget's id into this intent.
         */
        fun afterPin(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, WidgetSetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or fillableFlag(),
            startsWhileVisible(),
        )

        private fun fillableFlag(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

        /** Lets the launcher's callback start setup while the app is still on screen behind its sheet. */
        private fun startsWhileVisible(): Bundle? = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> ActivityOptions.makeBasic()
                .setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE)
                .toBundle()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> @Suppress("DEPRECATION") ActivityOptions.makeBasic()
                .setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                .toBundle()
            else -> null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val widget = BusuWidget.of(this, appWidgetId)
        // backing out of the launcher's add flow leaves the new widget off the home screen
        setResult(RESULT_CANCELED, result(appWidgetId))
        if (widget == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        val store = WidgetConfigStore(this)
        setContent {
            SetupTheme {
                val kind = widget.widget.boardKind
                if (kind == null) {
                    StationSetup(onPick = { station ->
                        store.setStation(appWidgetId, station)
                        done(appWidgetId)
                    })
                } else {
                    BoardSetup(
                        widget = widget,
                        kind = kind,
                        initial = store.slots(appWidgetId, kind),
                        onDone = { slots ->
                            store.setSlots(appWidgetId, slots)
                            done(appWidgetId)
                        },
                    )
                }
            }
        }
    }

    private fun done(appWidgetId: Int) {
        lifecycleScope.launch {
            BusuWidgets.update(applicationContext, appWidgetId)
            setResult(RESULT_OK, result(appWidgetId))
            finish()
        }
    }

    private fun result(appWidgetId: Int) = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)

    @Composable
    private fun SetupTheme(content: @Composable () -> Unit) {
        val appearance by rememberUserSettings().appearance.collectAsStateWithLifecycle(Appearance.SYSTEM)
        BusuTheme(darkTheme = appearance.isDark(isSystemInDarkTheme())) {
            Box(Modifier.fillMaxSize().background(Busu.colors.screen)) { content() }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun BoardSetup(widget: BusuWidget, kind: BoardKind, initial: List<String?>, onDone: (List<String?>) -> Unit) {
        var timetable by remember { mutableStateOf<WidgetTimetable?>(null) }
        var failed by remember { mutableStateOf(false) }
        var attempt by remember { mutableIntStateOf(0) }
        LaunchedEffect(attempt) {
            failed = false
            timetable = loadTimetable()
            failed = timetable == null
        }
        val slots = remember { mutableStateListOf(*initial.toTypedArray()) }
        var editing by rememberSaveable { mutableStateOf<Int?>(if (kind.slots == 1) 0 else null) }
        val slot = editing
        BackHandler(enabled = slot != null && kind.slots > 1) { editing = null }

        Scaffold(
            containerColor = Busu.colors.screen,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(widget.title)) },
                    navigationIcon = { BackButton(onClick = { if (slot != null && kind.slots > 1) editing = null else finish() }) },
                    actions = {
                        if (slot == null) TextButton(onClick = { onDone(slots.toList()) }) { Text(stringResource(R.string.settings_done)) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
                )
            },
        ) { padding ->
            val loaded = timetable
            when {
                loaded == null && failed -> OfflineStatus(onRetry = { attempt++ }, modifier = Modifier.padding(padding))
                loaded == null -> Unit
                slot == null -> SlotList(kind, slots, loaded, Modifier.padding(padding)) { editing = it }
                else -> LinePicker(kind, loaded, slots[slot], Modifier.padding(padding)) { picked ->
                    slots[slot] = picked
                    if (kind.slots == 1) onDone(slots.toList()) else editing = null
                }
            }
        }
    }

    /** The saved timetables, or a first save now when the app never had one. */
    private suspend fun loadTimetable(): WidgetTimetable? =
        graph.widgetTimetables.load() ?: run {
            graph.widgetTimetables.refresh()
            graph.widgetTimetables.load()
        }

    @Composable
    private fun SlotList(kind: BoardKind, slots: List<String?>, timetable: WidgetTimetable, modifier: Modifier, onEdit: (Int) -> Unit) {
        Column(modifier.padding(horizontal = DS.Space.l), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            slots.forEachIndexed { index, picked ->
                SettingsSegment(segmentShape(index, slots.lastIndex)) {
                    SettingsRow(
                        icon = SettingsIcons.Bus,
                        title = stringResource(slotTitle(kind, index)),
                        value = picked?.let { label(it, timetable) } ?: stringResource(R.string.widget_setup_from_favorites),
                        onClick = { onEdit(index) },
                    )
                }
            }
        }
    }

    /** Favorites first, then every line; for the one-terminal widget, each line once per terminal. */
    @Composable
    private fun LinePicker(kind: BoardKind, timetable: WidgetTimetable, selected: String?, modifier: Modifier, onPick: (String?) -> Unit) {
        val routes by graph.repository.routes.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { graph.repository.recover() }
        val byName = remember(routes) { routes.associateBy { it.shortName } }
        var query by rememberSaveable { mutableStateOf("") }
        val choices = remember(timetable, kind) { choices(kind, timetable) }
        val shown = remember(choices, query) { choices.matching(query) }
        LazyColumn(modifier, contentPadding = PaddingValues(DS.Space.l), verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            item(key = "query") {
                QueryBox(query, onQueryChange = { query = it }, placeholder = stringResource(R.string.widget_setup_search_lines))
            }
            if (query.isBlank()) {
                item(key = "favorite") {
                    PickerRow(selected == null, { onPick(null) }) {
                        Text(stringResource(R.string.widget_setup_from_favorites), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            items(shown, key = { it.id }) { choice ->
                PickerRow(selected == choice.id, { onPick(choice.id) }) {
                    val route = byName[choice.line]
                    LineNumber(
                        shortName = choice.line,
                        color = route?.color() ?: MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(64.dp),
                        size = 28.sp,
                    )
                    Text(
                        text = choice.terminals,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    @Composable
    private fun PickerRow(selected: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DS.Radii.card))
                .background(Busu.colors.cardInterior)
                .clickable(onClick = onClick)
                .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(DS.Space.m), verticalAlignment = Alignment.CenterVertically) {
                content()
            }
            if (selected) Icon(SettingsIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun StationSetup(onPick: (FavoriteStation) -> Unit) {
        val scope = rememberCoroutineScope()
        val starred by graph.favoriteStations.stations.collectAsStateWithLifecycle<List<FavoriteStation>?>(null)
        LaunchedEffect(Unit) { graph.repository.recover() }
        Scaffold(
            containerColor = Busu.colors.screen,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.widget_station_title)) },
                    navigationIcon = { BackButton(onClick = ::finish) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
                )
            },
        ) { padding ->
            StationSearch(
                repository = graph.repository,
                starred = starred,
                onRetry = { scope.launch { graph.repository.recover() } },
                onSelect = { onPick(FavoriteStation(it.stopId, it.stopName)) },
                modifier = Modifier.padding(padding),
            )
        }
    }
}

/** One row of a line picker: the saved id, the line, and the terminals it shows. */
private data class LineChoice(val id: String, val line: String, val terminals: String) : MatchableRoute {
    override val shortName: String get() = line
}

/** Lines matched like the app's line search ("31M" finds "M31"), then the rest whose terminals match. */
private fun List<LineChoice>.matching(query: String): List<LineChoice> {
    if (query.isBlank()) return this
    val byLine = RouteMatching.filter(this, query).toSet()
    val folded = StationMatching.fold(query.trim())
    return byLine.toList() + filter { it !in byLine && StationMatching.fold(it.terminals).contains(folded) }
}

private fun choices(kind: BoardKind, timetable: WidgetTimetable): List<LineChoice> = timetable.pickerOrder.flatMap { line ->
    val names = line.terminals.map { TerminalName.display(it.name) }
    if (kind == BoardKind.TERMINAL) {
        names.mapIndexed { index, name -> LineChoice(LineTerminal(line.shortName, index).id, line.shortName, name) }
    } else {
        listOf(LineChoice(line.shortName, line.shortName, names.joinToString(" – ")))
    }
}

/** "35 · Zorilor" for a picked terminal, "35" for a picked line. */
private fun label(id: String, timetable: WidgetTimetable): String {
    val pick = LineTerminal.parse(id) ?: return id
    val terminal = timetable.line(pick.line)?.terminals?.getOrNull(pick.index)?.name ?: return pick.line
    return "${pick.line} · ${TerminalName.display(terminal)}"
}

private fun slotTitle(kind: BoardKind, index: Int): Int = when {
    kind.slots == 1 -> R.string.widget_setup_line
    else -> listOf(
        R.string.widget_setup_first_line,
        R.string.widget_setup_second_line,
        R.string.widget_setup_third_line,
        R.string.widget_setup_fourth_line,
    )[index]
}
