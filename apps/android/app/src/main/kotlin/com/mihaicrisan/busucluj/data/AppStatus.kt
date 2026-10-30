package com.mihaicrisan.busucluj.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.OffsetDateTime

/**
 * `busu-cluj.app/status.json`, the remote switch for the app gate. Served by the
 * landing site, so it stays up while the backend is down for maintenance.
 * Twin of iOS `AppStatus`.
 */
@Serializable
data class AppStatus(
    val minVersion: MinVersion? = null,
    val maintenance: Maintenance? = null,
) {
    @Serializable
    data class MinVersion(val android: String? = null)

    @Serializable
    data class Message(val ro: String? = null, val en: String? = null) {
        /**
         * The message in the app's language (English for anything but Romanian);
         * null when that one is missing or blank, so the screen says its generic line.
         */
        fun text(language: String): String? = (if (language == "ro") ro else en)?.takeIf { it.isNotBlank() }
    }

    @Serializable
    data class Maintenance(
        val active: Boolean,
        /** ISO 8601. A malformed one is dropped rather than failing the whole file. */
        val until: String? = null,
        val message: Message? = null,
    ) {
        val untilInstant: Instant?
            get() = until?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }
    }

    /** Update required beats maintenance; a missing or unreadable field gates nothing. */
    fun screen(appVersion: String, now: Instant): AppGateScreen? {
        val required = minVersion?.android?.let(SemanticVersion::parse)
        val current = SemanticVersion.parse(appVersion)
        if (required != null && current != null && current < required) return AppGateScreen.UpdateRequired
        if (maintenance?.active == true) {
            return AppGateScreen.Maintenance(maintenance.message, maintenance.untilInstant?.takeIf { it > now })
        }
        return null
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Fails open: text that doesn't decode gates nothing. */
        fun screen(body: String, appVersion: String, now: Instant): AppGateScreen? =
            runCatching { json.decodeFromString<AppStatus>(body) }.getOrNull()?.screen(appVersion, now)
    }
}

/** What blocks the app, if anything. */
sealed interface AppGateScreen {
    data object UpdateRequired : AppGateScreen

    /** [message] is picked by language on screen, so a language switch follows it. */
    data class Maintenance(val message: AppStatus.Message?, val until: Instant?) : AppGateScreen
}
