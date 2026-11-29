package ui

import java.time.LocalTime

enum class LogSeverity {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

enum class LogEntryType {
    NORMAL,
    SPACER,
    DIVIDER
}

data class LogEntry(
    val time: LocalTime,
    val severity: LogSeverity,
    val scope: String?,
    val message: String,
    val type: LogEntryType = LogEntryType.NORMAL
)
