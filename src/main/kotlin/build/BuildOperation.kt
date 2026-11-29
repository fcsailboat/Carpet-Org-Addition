package build

/**
 * 构建相关操作。
 */
sealed class BuildOperation(val displayName: String) {
    /**
     * 走 JarBuilder 的专用构建流程。
     */
    data object Build : BuildOperation("构建")

    /**
     * 切换分支后直接执行的 Gradle 任务。
     */
    sealed class GradleTask(
        displayName: String,
        val taskName: String,
        val isAudit: Boolean
    ) : BuildOperation(displayName) {
        data object MixinAuditClient :
            GradleTask("运行客户端Mixin审查", "runClientMixinAudit", true)

        data object MixinAuditServer :
            GradleTask("运行服务端Mixin审查", "runServerMixinAudit", true)

        data object RunClient : GradleTask("运行客户端", "runClient", false)

        data object RunServer : GradleTask("运行服务端", "runServer", false)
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
