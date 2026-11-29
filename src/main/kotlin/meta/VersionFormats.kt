package meta

/**
 * 版本分支的合法性判断。
 */
object VersionFormats {
    fun isValid(version: String): Boolean {
        return version.matches(Regex("\\d+\\.\\d+")) ||
                version.matches(Regex("\\d+\\.\\d+\\.\\d+"))
    }
}
