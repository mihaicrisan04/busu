package com.mihaicrisan.busucluj.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class AppStatusTest {
    private val now = Instant.parse("2026-10-28T18:00:00Z")

    private fun screen(json: String, version: String = "1.2.0") = AppStatus.screen(json, version, now)

    private fun status(
        minVersion: String = "1.0.0",
        active: Boolean = false,
        until: String = "null",
        ro: String = "null",
        en: String = "null",
    ) = """
        {
          "minVersion": { "ios": "9.9.9", "android": "$minVersion" },
          "maintenance": { "active": $active, "until": $until, "message": { "ro": $ro, "en": $en } }
        }
    """.trimIndent()

    private fun v(text: String) = requireNotNull(SemanticVersion.parse(text)) { text }

    // version compare

    @Test
    fun `versions compare numerically`() {
        assertTrue(v("1.0.0") < v("1.0.1"))
        assertTrue(v("1.9.0") < v("1.10.0"))
        assertTrue(v("1.2.3") < v("2.0.0"))
        assertEquals(0, v("1.2.0").compareTo(v("1.2.0")))
        assertEquals(v("1.2.0"), v("1.2"))
        assertEquals(v("2.0.0"), v("2"))
    }

    @Test
    fun `malformed versions are rejected`() {
        listOf("", "1.", "1..0", "1.0.0.0", "v1.0.0", "1.0.0-beta", "-1.0.0", "+1.0.0", "1.a.0", " 1.0.0").forEach {
            assertNull(it, SemanticVersion.parse(it))
        }
    }

    // gate decision

    @Test
    fun `shipped file gates nothing`() {
        val shipped = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "apps/landing/public/status.json") }
            .first { it.exists() }
        assertNull(AppStatus.screen(shipped.readText(), "1.0.0", now))
    }

    @Test
    fun `older version must update`() {
        assertEquals(AppGateScreen.UpdateRequired, screen(status(minVersion = "1.3.0")))
        assertNull(screen(status(minVersion = "1.2.0")))
        assertNull(screen(status(minVersion = "1.1.9")))
    }

    @Test
    fun `update beats maintenance`() {
        assertEquals(AppGateScreen.UpdateRequired, screen(status(minVersion = "2.0.0", active = true)))
    }

    @Test
    fun `active maintenance gates`() {
        assertEquals(
            AppGateScreen.Maintenance(AppStatus.Message(en = "Moving servers"), Instant.parse("2026-10-28T20:30:00Z")),
            screen(status(active = true, until = "\"2026-10-28T22:30:00+02:00\"", en = "\"Moving servers\"")),
        )
        assertNull(screen(status(active = false, en = "\"Moving servers\"")))
    }

    @Test
    fun `past or malformed eta is dropped`() {
        val generic = AppGateScreen.Maintenance(AppStatus.Message(), null)
        assertEquals(generic, screen(status(active = true, until = "\"2026-10-28T17:00:00Z\"")))
        assertEquals(generic, screen(status(active = true, until = "\"22:30\"")))
    }

    @Test
    fun `fails open on bad json`() {
        assertNull(screen(""))
        assertNull(screen("<html>404</html>"))
        assertNull(screen("""{ "maintenance": { "active": "yes" } }"""))
        assertNull(screen("""{ "minVersion": { "android": 2 } }"""))
    }

    @Test
    fun `unreadable min version gates nothing`() {
        assertNull(screen(status(minVersion = "latest")))
        assertNull(screen(status(minVersion = "9.0.0"), version = ""))
        assertNull(screen("{}"))
    }

    // message language

    @Test
    fun `message follows the app language`() {
        val message = AppStatus.Message(ro = "Revin imediat", en = "Back soon")
        assertEquals("Revin imediat", message.text("ro"))
        assertEquals("Back soon", message.text("en"))
        assertEquals("Back soon", message.text("de"))
    }

    @Test
    fun `missing or blank message falls back to generic`() {
        assertNull(AppStatus.Message(ro = null, en = "Back soon").text("ro"))
        assertNull(AppStatus.Message(ro = "  ", en = "Back soon").text("ro"))
    }

    // developer override

    @Test
    fun `forced maintenance shows an eta ahead`() {
        val forced = AppGateOverride.MAINTENANCE.screen(now) as AppGateScreen.Maintenance
        assertEquals(Instant.parse("2026-10-28T20:00:00Z"), forced.until)
        assertEquals(AppGateScreen.UpdateRequired, AppGateOverride.UPDATE_REQUIRED.screen(now))
    }
}
