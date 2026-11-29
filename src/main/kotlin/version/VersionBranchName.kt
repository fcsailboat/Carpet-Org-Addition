package version

/**
 * 版本分支名的合法性判断。
 */
object VersionBranchName {
    fun isValid(branchName: String): Boolean {
        return branchName.matches(Regex("\\d+\\.\\d+")) ||
                branchName.matches(Regex("\\d+\\.\\d+\\.\\d+"))
    }
}
