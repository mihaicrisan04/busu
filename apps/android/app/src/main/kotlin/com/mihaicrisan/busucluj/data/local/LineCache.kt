package com.mihaicrisan.busucluj.data.local

import com.mihaicrisan.busucluj.data.LenientJson
import com.mihaicrisan.busucluj.data.convex.dto.FullLine
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The lines opened before, one file each in [directory]. A file that's missing,
 * cut short or from a build that saved something else reads as a line never
 * opened. Files rather than a Room table, so there is no schema to migrate.
 * Twin of iOS `LineCache`.
 */
class LineCache(private val directory: File, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val writing = Mutex()

    suspend fun read(routeId: Int): FullLine? = withContext(io) {
        try {
            LenientJson.decodeFromString<FullLine>(file(routeId).readText())
                .takeIf { it.hasEveryPart && it.bundle.route.routeId == routeId }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) { // SerializationException is one
            null
        }
    }

    suspend fun write(line: FullLine) = withContext(io) {
        writing.withLock {
            try {
                directory.mkdirs()
                // renamed into place, so a crash halfway leaves the old copy whole
                val whole = File(directory, "line.tmp")
                whole.writeText(LenientJson.encodeToString(line))
                if (!whole.renameTo(file(line.bundle.route.routeId))) throw IOException("line not renamed")
            } catch (e: IOException) {
                Telemetry.report(e, "cache.line")
            }
        }
    }

    private fun file(routeId: Int) = File(directory, "$routeId.json")
}
