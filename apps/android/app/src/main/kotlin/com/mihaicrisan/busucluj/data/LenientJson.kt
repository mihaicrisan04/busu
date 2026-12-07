package com.mihaicrisan.busucluj.data

import kotlinx.serialization.json.Json

/** The app's JSON: unknown keys are skipped, so a newer backend, feed or saved value still decodes. */
val LenientJson = Json { ignoreUnknownKeys = true }
