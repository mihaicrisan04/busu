package com.mihaicrisan.busucluj.widget

import java.util.Locale

/**
 * Short display names for the scraped CTP terminals ("Disp. Zorilor" → "Zorilor",
 * "P-ta Garii Noi" → "P-ța Garii Noi", "M-Primaria Dezmir Pl." → "Primaria Dezmir").
 * A stopgap until the backend carries curated names. Twin of iOS `TerminalName`.
 */
object TerminalName {
    fun display(raw: String): String {
        var name = raw.trim()
        for (prefix in listOf("Disp. ", "Disp.", "M-")) name = name.removePrefix(prefix)
        for (suffix in listOf(" Pl.", " Pl")) name = name.removeSuffix(suffix)
        for (square in listOf("P-ta. ", "P-ta ")) {
            if (name.startsWith(square)) name = "P-ța " + name.removePrefix(square)
        }
        if (name.length > 3 && name == name.uppercase(Locale.ROOT)) {
            name = name.lowercase(Locale.ROOT).split(" ").joinToString(" ") { word ->
                word.replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
        }
        return name.trim()
    }
}
