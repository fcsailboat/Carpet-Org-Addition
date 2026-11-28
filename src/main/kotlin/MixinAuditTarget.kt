/**
 * Mixin审查在哪个端运行。
 */
enum class MixinAuditTarget(
    val configValue: String,
    val displayName: String,
    val auditTask: String,
    val fallbackTask: String
) {
    CLIENT("client", "客户端", "runClientMixinAudit", "runClient"),
    SERVER("server", "服务端", "runServerMixinAudit", "runServer");

    companion object {
        fun fromConfigValue(value: String?): MixinAuditTarget {
            return entries.firstOrNull { it.configValue == value } ?: CLIENT
        }
    }
}
