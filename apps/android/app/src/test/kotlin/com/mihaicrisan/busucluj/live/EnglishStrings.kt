package com.mihaicrisan.busucluj.live

import android.content.res.Resources
import com.mihaicrisan.busucluj.R
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Resources whose getString answers from the app's English strings files, so text built from them is checked as it reads. */
@Suppress("DEPRECATION")
class EnglishStrings : Resources(null, null, null) {
    override fun getString(id: Int): String = values.getValue(names.getValue(id))

    override fun getString(id: Int, vararg formatArgs: Any?): String = String.format(Locale.ROOT, getString(id), *formatArgs)

    private companion object {
        val names: Map<Int, String> = R.string::class.java.fields.associate { it.getInt(null) to it.name }

        val values: Map<String, String> = File("src/main/res/values").listFiles { file -> file.name.startsWith("strings") }!!
            .flatMap { file ->
                val strings = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string")
                (0 until strings.length).map { strings.item(it) as Element }
            }
            .associate { it.getAttribute("name") to it.textContent.replace("\\'", "'").replace("\\\"", "\"") }
    }
}
