package config

/**
 * 暂存区在构建前存在文件时的处理策略
 */
enum class StagingConflictStrategy(
    val configValue: String,
    val displayName: String
) {
    ASK_EVERY_TIME("ask_every_time", "每次询问"),
    ARCHIVE_STAGING_FILES("archive_staging_files", "自动归档"),
    IGNORE_STAGING_FILES("ignore_staging_files", "自动忽略");

    companion object {
        fun fromConfigValue(value: String?): StagingConflictStrategy {
            return entries.firstOrNull { it.configValue == value } ?: ASK_EVERY_TIME
        }
    }
}
