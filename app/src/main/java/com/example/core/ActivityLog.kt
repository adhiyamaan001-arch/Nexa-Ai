package com.example.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class LogSeverity(val label: String) {
    INFO("INFO"),
    BRIDGE("BRIDGE"),
    WARN("WARN"),
    ERROR("ERROR"),
}

enum class LogCategory(val label: String) {
    ENGINE("ENGINE"),
    WEBVIEW("WEBVIEW"),
    BRIDGE("BRIDGE"),
    NETWORK("NET"),
    PERMISSION("PERM"),
    TTS("TTS"),
    STT("STT"),
    APPS("APPS"),
}

data class ActivityLogEntry(
    val id: Long,
    val timestampMs: Long,
    val severity: LogSeverity,
    val category: LogCategory,
    val message: String,
    val detail: String? = null,
) {
    fun formattedTime(): String {
        val formatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return formatter.format(Date(timestampMs))
    }

    fun toExportLine(): String {
        val base = "[${formattedTime()}] [${severity.label}] [${category.label}] $message"
        return if (detail.isNullOrBlank()) base else "$base\n  ↳ $detail"
    }
}

class ActivityLogRepository(
    private val maxEntries: Int = 500,
) {
    private val idGenerator = AtomicLong(1L)
    private val _entries = MutableStateFlow<List<ActivityLogEntry>>(emptyList())
    val entries: StateFlow<List<ActivityLogEntry>> = _entries.asStateFlow()

    fun log(
        severity: LogSeverity,
        category: LogCategory,
        message: String,
        detail: String? = null,
    ) {
        val entry = ActivityLogEntry(
            id = idGenerator.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            severity = severity,
            category = category,
            message = message,
            detail = detail?.take(2000),
        )
        _entries.update { current ->
            val updated = ArrayList<ActivityLogEntry>(minOf(current.size + 1, maxEntries))
            updated.add(entry)
            val keep = minOf(current.size, maxEntries - 1)
            for (i in 0 until keep) {
                updated.add(current[i])
            }
            updated
        }
    }

    fun info(category: LogCategory, message: String, detail: String? = null) =
        log(LogSeverity.INFO, category, message, detail)

    fun bridge(message: String, detail: String? = null) =
        log(LogSeverity.BRIDGE, LogCategory.BRIDGE, message, detail)

    fun warn(category: LogCategory, message: String, detail: String? = null) =
        log(LogSeverity.WARN, category, message, detail)

    fun error(category: LogCategory, message: String, detail: String? = null) =
        log(LogSeverity.ERROR, category, message, detail)

    fun clear() {
        _entries.value = emptyList()
        info(LogCategory.ENGINE, "Activity log buffer cleared")
    }

    fun exportText(filter: LogSeverity? = null): String {
        val filtered = if (filter == null) {
            _entries.value
        } else {
            _entries.value.filter { it.severity == filter }
        }
        return filtered.joinToString(separator = "\n") { it.toExportLine() }
    }
}
