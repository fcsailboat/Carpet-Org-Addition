package ui

import java.time.LocalTime

enum class LogLevel {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
    DIVIDER,
    SPACER
}

data class LogEntry(
    val time: LocalTime,
    val level: LogLevel,
    val scope: String?,
    val message: String
)
