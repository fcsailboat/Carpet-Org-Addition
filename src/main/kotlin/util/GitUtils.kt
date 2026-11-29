package util

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.errors.RepositoryNotFoundException
import org.eclipse.jgit.lib.BranchTrackingStatus
import java.nio.file.Path

fun listBranch(path: Path): List<String> {
    return try {
        Git.open(path.toFile()).use { git ->
            git.branchList().call().map { it.name.replace("refs/heads/", "") }
        }
    } catch (_: RepositoryNotFoundException) {
        listOf()
    }
}

/**
 * 统计本地分支相对于其上游分支的传出提交数量，未设置上游分支（或上游分支不存在）时返回null
 */
fun countOutgoingCommits(git: Git, branch: String): Int? {
    return BranchTrackingStatus.of(git.repository, branch)?.aheadCount
}
