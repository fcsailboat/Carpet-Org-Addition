package git

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.MergeResult
import org.eclipse.jgit.api.ResetCommand
import org.eclipse.jgit.errors.RepositoryNotFoundException
import org.eclipse.jgit.lib.Ref
import util.BranchDetails
import util.readBranchDetails
import version.VersionBranchName

class GitBranch {
    private val git: Git
    private val ref: () -> Ref
    val name: String

    private constructor(git: Git, refName: String) {
        this.git = git
        this.ref = { git.repository.exactRef(refName) ?: throw IllegalStateException("分支${this.name}不存在") }
        this.name = refName.replace("refs/heads/", "")
    }

    private fun isValidBranch(): Boolean {
        return VersionBranchName.isValid(this.name)
    }

    fun details(): BranchDetails? {
        return readBranchDetails(this.git, this.name)
    }

    fun acceptMerge(other: GitBranch, logger: (String) -> Unit): Boolean {
        if (this.name == other.name) {
            throw IllegalArgumentException("分支不应与自身合并")
        }
        val status = this.git.status().call()
        if (status.uncommittedChanges.isNotEmpty()) {
            throw IllegalStateException("工作区存在未提交修改，无法安全合并")
        }
        logger("切换到${this.name}分支")
        try {
            this.git.checkout().setName(this.name).call()
        } catch (e: Exception) {
            throw IllegalStateException("无法签出分支", e)
        }
        var reset = true
        var skipped = false
        try {
            val result = this.git.merge()
                .include(other.ref())
                .call()
            when (result.mergeStatus) {
                MergeResult.MergeStatus.FAST_FORWARD -> {
                    logger("已将${other.name}合并到${this.name}")
                }

                MergeResult.MergeStatus.ALREADY_UP_TO_DATE -> {
                    skipped = true
                    logger("${this.name}已是最新状态")
                }

                MergeResult.MergeStatus.MERGED -> {
                    logger("已将${other.name}合并到${this.name}")
                }

                MergeResult.MergeStatus.FAST_FORWARD_SQUASHED, MergeResult.MergeStatus.MERGED_SQUASHED, MergeResult.MergeStatus.MERGED_SQUASHED_NOT_COMMITTED -> {
                    throw GitBranchMergeException(this.name, other.name, "已合并，但未提交")
                }

                MergeResult.MergeStatus.CONFLICTING -> {
                    throw GitBranchMergeException(this.name, other.name, "合并冲突，需手动处理")
                }

                MergeResult.MergeStatus.ABORTED, MergeResult.MergeStatus.FAILED, MergeResult.MergeStatus.NOT_SUPPORTED -> {
                    throw GitBranchMergeException(this.name, other.name, "合并失败")
                }

                MergeResult.MergeStatus.MERGED_NOT_COMMITTED -> {
                    throw GitBranchMergeException(this.name, other.name, "可以合并，但无法提交")
                }

                MergeResult.MergeStatus.CHECKOUT_CONFLICT -> {
                    reset = false
                    throw GitBranchMergeException(
                        this.name,
                        other.name,
                        "存在签出冲突，检查工作区状态，提交或暂存本地修改后重试"
                    )
                }
            }
        } catch (e: Exception) {
            if (reset) {
                // 合并失败时回退本次合并产生的修改
                this.git.reset().setMode(ResetCommand.ResetType.HARD).call()
                logger("已回退合并！")
            }
            throw e
        }
        return skipped
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other == null || javaClass != other.javaClass) {
            return false
        }
        other as GitBranch
        return name == other.name
    }

    override fun hashCode(): Int {
        return this.name.hashCode()
    }

    companion object {
        fun listLocalBranch(git: Git): List<GitBranch> {
            return try {
                git.branchList()
                    .call()
                    .filter { it.name.startsWith("refs/heads/") }
                    .map { GitBranch(git, it.name) }
                    .filter { it.isValidBranch() }
            } catch (_: RepositoryNotFoundException) {
                listOf()
            }
        }
    }
}