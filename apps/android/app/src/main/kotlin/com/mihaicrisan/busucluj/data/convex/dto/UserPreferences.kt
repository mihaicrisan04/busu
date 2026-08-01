package com.mihaicrisan.busucluj.data.convex.dto

import kotlinx.serialization.Serializable

/**
 * Mirror of the `userPreferences:get` payload. The server normalises a missing
 * document to defaults, so this is never null on the wire. Add a property here
 * for each new synced setting.
 */
@Serializable
data class UserPreferencesDto(val detailedBusMarkers: Boolean = false)
