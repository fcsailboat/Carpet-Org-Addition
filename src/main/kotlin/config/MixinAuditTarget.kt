package config

/**
 * Mixin审查运行端。
 */
enum class MixinAuditTarget(
    val configValue: String,
    val displayName: String,
    val auditTask: String
) {
    CLIENT("client", "客户端", "runClientMixinAudit"),
    SERVER("server", "服务端", "runServerMixinAudit");

    companion object {
        fun fromConfigValue(value: String?): MixinAuditTarget {
            return entries.firstOrNull { it.configValue == value } ?: CLIENT
        }
    }
}
