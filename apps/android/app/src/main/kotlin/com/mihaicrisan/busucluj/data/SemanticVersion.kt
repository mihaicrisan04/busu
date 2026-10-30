package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.BuildConfig

/** `major.minor.patch`; missing parts count as zero, anything else isn't a version. */
data class SemanticVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, SemanticVersion::major, SemanticVersion::minor, SemanticVersion::patch)

    /** The version people talk about: "2" for a major release, "1.2" otherwise, never the patch. */
    val short: String get() = if (minor == 0 && patch == 0) "$major" else "$major.$minor"

    override fun toString() = "$major.$minor.$patch"

    companion object {
        /** This build's `versionName`. */
        val current: SemanticVersion by lazy { parse(BuildConfig.VERSION_NAME) ?: SemanticVersion(0, 0, 0) }

        fun parse(text: String): SemanticVersion? {
            val parts = text.split(".")
            if (parts.size !in 1..3 || parts.any { part -> part.isEmpty() || !part.all { it in '0'..'9' } }) return null
            val numbers = parts.map { it.toIntOrNull() ?: return null } + List(3 - parts.size) { 0 }
            return SemanticVersion(numbers[0], numbers[1], numbers[2])
        }
    }
}
