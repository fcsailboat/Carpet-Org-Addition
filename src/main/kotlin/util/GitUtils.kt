package util

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.errors.RepositoryNotFoundException
import org.eclipse.jgit.lib.BranchTrackingStatus
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class BranchDetails(
    val commitId: String,
    val commitMessage: String,
    val commitTime: String,
    val upstream: String?,
    val ahead: Int?,
    val behind: Int?
)

fun readBranchDetails(git: Git, branch: String): BranchDetails? {
    return try {
        val ref = git.repository.findRef("refs/heads/$branch") ?: return null
        val commit = git.repository.parseCommit(ref.objectId)
        val status = BranchTrackingStatus.of(git.repository, branch)
        val remote = git.repository.config.getString("branch", branch, "remote")
        val merge = git.repository.config.getString("branch", branch, "merge")
        val upstream = if (remote != null && merge != null) {
            "$remote/${merge.removePrefix("refs/heads/")}"
        } else {
            null
        }
        BranchDetails(
            commitId = commit.name.take(8),
            commitMessage = commit.shortMessage ?: "",
            commitTime = Instant.ofEpochSecond(commit.commitTime.toLong())
                .atZone(ZoneId.systemDefault())
                .format(TIME_FORMAT),
            upstream = upstream,
            ahead = status?.aheadCount,
            behind = status?.behindCount
        )
    } catch (_: Exception) {
        null
    }
}

fun readBranchDetails(path: Path, branch: String): BranchDetails? {
    return try {
        Git.open(path.toFile()).use { git ->
            readBranchDetails(git, branch)
        }
    } catch (_: Exception) {
        null
    }
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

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
