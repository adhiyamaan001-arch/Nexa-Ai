package com.example

import com.example.core.ActivityLogRepository
import com.example.core.LogCategory
import com.example.core.LogSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityLogRepositoryTest {

    @Test
    fun `ring buffer keeps newest entries up to maxEntries`() {
        val repo = ActivityLogRepository(maxEntries = 3)
        repo.info(LogCategory.ENGINE, "First")
        repo.info(LogCategory.ENGINE, "Second")
        repo.warn(LogCategory.BRIDGE, "Third")
        repo.error(LogCategory.TTS, "Fourth")

        val entries = repo.entries.value
        assertEquals(3, entries.size)
        assertEquals("Fourth", entries[0].message)
        assertEquals("Third", entries[1].message)
        assertEquals("Second", entries[2].message)
    }

    @Test
    fun `exportText filters by severity`() {
        val repo = ActivityLogRepository()
        repo.info(LogCategory.ENGINE, "Info message")
        repo.error(LogCategory.WEBVIEW, "TLS failure", "cert expired")

        val errorsOnly = repo.exportText(LogSeverity.ERROR)
        assertTrue(errorsOnly.contains("TLS failure"))
        assertTrue(errorsOnly.contains("cert expired"))
        assertTrue(!errorsOnly.contains("Info message"))
    }

    @Test
    fun `clear resets entries and logs clear event`() {
        val repo = ActivityLogRepository()
        repo.info(LogCategory.ENGINE, "A")
        repo.info(LogCategory.ENGINE, "B")

        repo.clear()
        val entries = repo.entries.value
        assertEquals(1, entries.size)
        assertEquals("Activity log buffer cleared", entries.first().message)
    }
}
