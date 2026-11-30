package build

/**
 * 构建相关操作。
 */
sealed class BuildOperation(
    val displayName: String,
    val logName: String
) {
    /**
     * 走专用构建流程。
     */
    data object Build : BuildOperation("构建", "build")

    /**
     * 切换分支后直接执行的 Gradle 任务。
     */
    sealed class GradleTask(
        displayName: String,
        logName: String,
        val taskName: String,
        val isAudit: Boolean
    ) : BuildOperation(displayName, logName) {
        data object MixinAuditClient :
            GradleTask("运行客户端Mixin审查", "client mixin audit", "runClientMixinAudit", true)

        data object MixinAuditServer :
            GradleTask("运行服务端Mixin审查", "server mixin audit", "runServerMixinAudit", true)

        data object RunClient :
            GradleTask("运行客户端", "run client", "runClient", false)

        data object RunServer :
            GradleTask("运行服务端", "run server", "runServer", false)
    }

    companion object {
        val entries: List<BuildOperation> = listOf(
            Build,
            GradleTask.MixinAuditClient,
            GradleTask.MixinAuditServer,
            GradleTask.RunClient,
            GradleTask.RunServer
        )
    }
}
