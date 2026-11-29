/**
 * 构建页可执行的操作。
 */
enum class BuildOperation(val displayName: String, val gradleTask: String?) {
    BUILD("构建", null),
    MIXIN_AUDIT_CLIENT("运行客户端Mixin审查", "runClientMixinAudit"),
    MIXIN_AUDIT_SERVER("运行服务端Mixin审查", "runServerMixinAudit"),
    RUN_CLIENT("运行客户端", "runClient"),
    RUN_SERVER("运行服务端", "runServer");

    val isBuild: Boolean
        get() = this == BUILD
}
