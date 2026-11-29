package config

import java.io.File
import java.nio.file.Path

/**
 * 设置窗口中一次性保存的完整配置。
 */
data class AppSettings(
    val workingDirectory: File,
    val selectionVersions: List<String>,
    val javaPaths: Map<String, Path>,
    val javaDepends: Map<String, Int>,
    val githubUsername: String,
    val stagingDirectory: File,
    val archiveDirectory: File,
    val defaultSkipTests: Boolean,
    val stagingConflictStrategy: StagingConflictStrategy,
    val mixinAuditTarget: MixinAuditTarget,
    val autoArchiveAfterPublish: Boolean,
    val restoreBranchAfterTest: Boolean
)
