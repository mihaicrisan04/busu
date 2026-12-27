package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.SyncManager
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps the widgets' copy of every line's timetable: all three service days in
 * the schedules cache, brought up to date at most twice a day by downloading what
 * changed (or in full on demand from Settings). It [redraw]s the widgets whenever what they show changes: a
 * rebuilt copy or new favorites. The widgets never go online for timetables.
 * Twin of iOS `WidgetTimetableSync`.
 */
class WidgetTimetables(
    private val repository: TransitDataRepository,
    private val sync: SyncManager,
    private val favoriteRoutes: FavoriteRouteDao,
    scope: CoroutineScope,
    private val redraw: suspend () -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val parsed = Mutex()

    /** The parsed lines and the [SyncManager.schedulesRevision] they were read at: line pages write the same table. */
    private var lines: Pair<Long, List<WidgetTimetable.Line>>? = null

    private val _savedAt = MutableStateFlow(sync.allSchedulesCachedAt()?.let(Instant::ofEpochMilli))

    /** When the timetables were last saved, null until the first time. */
    val savedAt: StateFlow<Instant?> = _savedAt.asStateFlow()

    init {
        scope.launch {
            favoriteRoutes.observeAll()
                .map { favorites -> favorites.map { it.shortName } }
                .distinctUntilChanged()
                .drop(1)
                .collect { redraw() }
        }
    }

    /**
     * Rebuilds when the saved copy is missing, older than [MAX_AGE_MS], or [force]d,
     * then redraws the widgets. False when the fetch failed or left no timetables;
     * the previous copy stays in place. A copy is only patched for [MAX_PATCHED_MS],
     * then downloaded whole again: a change that ever slipped past the versions
     * can't stay wrong for good. Three whole-network days are a big read, so it
     * never runs on the main thread, whoever calls.
     */
    suspend fun refresh(force: Boolean = false): Boolean = withContext(Dispatchers.Default) {
        val savedAt = sync.allSchedulesCachedAt()
        if (!force && savedAt != null && now() - savedAt in 0 until MAX_AGE_MS) return@withContext true
        val downloadedAt = sync.allSchedulesDownloadedAt()
        val patches = !force && downloadedAt != null && now() - downloadedAt in 0 until MAX_PATCHED_MS
        val saved = if (patches) sync.getAllCachedSchedules() else emptyList()
        val changes = repository.fetchScheduleChanges(saved) ?: return@withContext false
        if (changes.changed.isEmpty() && changes.removed.size >= saved.size) return@withContext false
        if (patches) sync.applyScheduleChanges(changes) else sync.cacheAllSchedules(changes.changed)
        _savedAt.value = sync.allSchedulesCachedAt()?.let(Instant::ofEpochMilli)
        redraw()
        true
    }

    /** The saved timetables with the favorites, newest first; null until saved once. */
    suspend fun load(): WidgetTimetable? = withContext(Dispatchers.Default) {
        sync.allSchedulesCachedAt() ?: return@withContext null
        val lines = parsed.withLock {
            val revision = sync.schedulesRevision
            lines?.takeIf { it.first == revision }?.second
                ?: WidgetTimetable.lines(sync.getAllCachedSchedules()).also { lines = revision to it }
        }
        val favorites = favoriteRoutes.all().map { it.shortName }.distinct()
        WidgetTimetable(lines, favorites)
    }

    /** The starred lines' numbers: they lead the station widget's rows. */
    suspend fun starredLines(): Set<String> = favoriteRoutes.all().mapTo(mutableSetOf()) { it.shortName }

    companion object {
        const val MAX_AGE_MS = 12 * 60 * 60 * 1000L
        const val MAX_PATCHED_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
