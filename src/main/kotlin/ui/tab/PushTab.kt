package ui.tab

import Publisher
import config.AppConfiguration
import javafx.beans.property.BooleanProperty
import javafx.beans.property.SimpleBooleanProperty
import javafx.concurrent.Task
import javafx.concurrent.Worker
import javafx.scene.control.Button
import javafx.scene.control.ListCell
import javafx.scene.control.ListView
import javafx.scene.control.Tooltip
import javafx.scene.control.cell.CheckBoxListCell
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.util.Callback
import org.eclipse.jgit.api.Git
import ui.LogSeverity
import ui.UniqueListPane
import ui.WorkStateHolder
import ui.WorkStatus
import util.countOutgoingCommits
import util.listVersionBranches
import util.readBranchDetails
import util.stripTerminalControl
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.*
import java.util.concurrent.TimeUnit

class PushTab : SkeletonTab(true, true) {
    private val listView = UniqueListPane<String>()
    private val checkStates = HashMap<String, BooleanProperty>()
    private val outgoingCommitCounts = HashMap<String, Int?>()
    private var reloadPending = false
    private val stateHolder = WorkStateHolder(WorkStatus.READY)

    init {
        this.addCurrentProceed()
        this.addVersionList()
        this.addStartButton()
        this.addProgressBar("进度")
        this.stateHolder.addChangeListener {
            this.setProgressAnimationActive(it == WorkStatus.RUNNING)
        }
        this.onFileChooserUpdate()
    }

    private fun addVersionList() {
        this.listView.cellFactory = Callback<ListView<String>, ListCell<String>> {
            object : CheckBoxListCell<String>({ item ->
                checkStates.getOrPut(item) { SimpleBooleanProperty(false) }
            }) {
                override fun updateItem(item: String?, empty: Boolean) {
                    super.updateItem(item, empty)
                    if (empty || item == null) {
                        tooltip = null
                        return
                    }
                    val count = this@PushTab.outgoingCommitCounts[item]
                    text = when {
                        count == null -> "$item（无上游分支）"
                        count > 0 -> "$item（${count}个传出提交）"
                        else -> item
                    }
                    tooltip = (when (count) {
                        null -> {
                            Tooltip("无上游分支")
                        }

                        0 -> Tooltip("无传出提交")
                        else -> Tooltip("传出提交：${count}个")
                    })
                }
            }.apply {
                this.isDisable = stateHolder.workState != WorkStatus.READY
                stateHolder.addChangeListener {
                    this.isDisable = it != WorkStatus.READY
                }
            }
        }
        val refreshButton = Button("刷新")
        refreshButton.maxWidth = Double.MAX_VALUE
        refreshButton.onAction = {
            this.scrollLogsToLatest()
            this.onFileChooserUpdate()
        }
        this.listView.selectionModel?.selectedItemProperty()?.addListener { _, _, branch ->
            this.showBranchProperties(branch)
        }
        this.stateHolder.addChangeListener {
            refreshButton.isDisable = it != WorkStatus.READY
        }
        this.listView.setPlaceholder("未找到版本分支，请检查设置中的工作目录")
        this.addListPanel("选择分支", this.listView, refreshButton)
    }

    private fun addStartButton() {
        val box = HBox()
        val button = Button()
        button.styleClass.add("primary-button")
        box.children.add(button)
        HBox.setHgrow(button, Priority.ALWAYS)
        button.maxWidth = Double.MAX_VALUE
        this.stateHolder.addChangeListener {
            button.isDisable = it == WorkStatus.STOPPING
        }
        this.stateHolder.addChangeListener {
            if (it == WorkStatus.READY) {
                this.setCurrentProceed("当前分支", "无")
            }
        }
        this.stateHolder.addChangeListener {
            if (it == WorkStatus.STOPPING) {
                this.stateHolder.cancel = true
            }
        }
        this.stateHolder.addChangeListener {
            button.setDangerStyle(it == WorkStatus.RUNNING || it == WorkStatus.STOPPING)
            when (it) {
                WorkStatus.RUNNING -> this.markStatusRunning()
                WorkStatus.STOPPING -> this.markStatusStopping()
                else -> {}
            }
            when (it) {
                WorkStatus.READY -> {
                    button.text = "开始推送"
                }

                WorkStatus.RUNNING -> {
                    button.text = "停止推送"
                }

                WorkStatus.STOPPING -> {
                    button.text = "正在停止..."
                }
            }
        }
        this.stateHolder.changeWorkState(WorkStatus.READY)
        button.setOnAction {
            this.scrollLogsToLatest()
            when (this.stateHolder.workState) {
                WorkStatus.RUNNING -> this.stateHolder.changeWorkState(WorkStatus.STOPPING)
                WorkStatus.READY -> this.startPushTask()
                else -> {}
            }
        }
        this.leftBox.children.add(box)
    }

    private fun showBranchProperties(branch: String?) {
        if (branch == null) {
            this.propertiesPanel.clear()
            return
        }
        val rows = mutableListOf(
            "分支" to branch,
            "Java版本" to AppConfiguration.getJavaDependVersion(branch).toString()
        )
        val details = readBranchDetails(AppConfiguration.getDefaultWorkingDirectory().toPath(), branch)
        if (details != null) {
            rows.add("最新提交" to "${details.commitId} ${details.commitMessage}".trim())
            rows.add("提交时间" to details.commitTime)
            if (details.upstream != null) {
                rows.add("上游分支" to details.upstream)
            }
            rows.add("传出提交" to (details.ahead?.toString() ?: "无上游分支"))
        } else {
            rows.add("传出提交" to (this.outgoingCommitCounts[branch]?.toString() ?: "无上游分支"))
        }
        this.propertiesPanel.show(rows)
    }

    private fun startPushTask() {
        val selected = this.listView.toList().filter { it.isChecked() }.reversed()
        if (selected.isEmpty()) {
            this.logWarning("未选择任何分支！")
            return
        }
        val list = selected.filter { (this.outgoingCommitCounts[it] ?: 1) != 0 }
        val skipped = selected.filter { this.outgoingCommitCounts[it] == 0 }
        if (list.isEmpty()) {
            this.logWarning("所选分支均无传出提交，无需推送。")
            return
        }
        this.stateHolder.changeWorkState(WorkStatus.RUNNING)
        this.stateHolder.cancel = false
        this.logMessage("开始推送${list.size}个分支：${list.joinToString("、")}")
        Publisher.LOGGER.info("Starting push of ${list.size} branches: ${list.joinToString()}")
        if (skipped.isNotEmpty()) {
            this.logWarning("以下分支无传出提交，已跳过：${skipped.joinToString("、")}")
        }
        val totals = list.size
        val task = object : Task<Unit>() {
            override fun call() = AppConfiguration.withConfigSnapshot {
                updateProgress(0L, totals.toLong())
                val workingDirectory = AppConfiguration.getDefaultWorkingDirectory()
                val targets = this@PushTab.resolvePushTargets(workingDirectory, list)
                for ((index, target) in targets.withIndex()) {
                    if (stateHolder.cancel) {
                        break
                    }
                    updateMessage(target.branch)
                    logEmptyMessage()
                    logDividingLineLater()
                    logMessageLater(
                        "正在推送分支：${target.branch} [${index + 1}/$totals]",
                        scope = target.branch
                    )
                    this@PushTab.pushTarget(target, workingDirectory)
                    if (stateHolder.cancel) {
                        break
                    }
                    logMessageLater("已推送分支：${target.branch}", LogSeverity.SUCCESS, target.branch)
                    updateProgress(index.toLong() + 1, totals.toLong())
                }
            }
        }
        task.progressProperty().addListener { _, _, newValue ->
            this.setProgress(newValue.toDouble(), totals)
        }
        task.messageProperty().addListener { _, _, newValue ->
            this.setCurrentProceed("当前分支", newValue)
        }
        task.addFinishedListener {
            try {
                when (it) {
                    Worker.State.SUCCEEDED -> {
                        if (this.stateHolder.cancel) {
                            this.logWarning("推送已停止！")
                            Publisher.LOGGER.warn("Push cancelled")
                        } else {
                            this.logSuccess("推送完成！")
                            Publisher.LOGGER.info("Push finished")
                        }
                    }

                    Worker.State.FAILED -> {
                        this.logError("推送中止！")
                        val e = task.exception
                        this.logError(e?.asString() ?: "未知错误")
                        Publisher.LOGGER.error("Cannot push: ", e)
                    }

                    else -> {}
                }
            } finally {
                this.stateHolder.changeWorkState(WorkStatus.READY)
                try {
                    this.onFileChooserUpdate()
                } catch (e: Exception) {
                    Publisher.LOGGER.error("Cannot refresh push branches: ", e)
                }
            }
        }
        this.startWorker(task, "Push Worker")
    }

    private fun resolvePushTargets(workingDirectory: File, branches: List<String>): List<PushTarget> {
        Git.open(workingDirectory).use { git ->
            val remotes = git.remoteList().call()
            val fallbackRemote = remotes.firstOrNull { it.name == "origin" }?.name
                ?: remotes.firstOrNull()?.name
                ?: throw IllegalStateException("仓库没有配置远程")
            val config = git.repository.config
            return branches.map { branch ->
                val remote = config.getString("branch", branch, "remote")
                    ?.takeIf { it.isNotBlank() && it != "." }
                val merge = config.getString("branch", branch, "merge")
                    ?.takeIf { it.isNotBlank() }
                PushTarget(
                    branch = branch,
                    remote = remote ?: fallbackRemote,
                    remoteRef = merge ?: "refs/heads/$branch",
                    hasUpstream = remote != null && merge != null
                )
            }
        }
    }

    private fun pushTarget(target: PushTarget, workingDirectory: File) {
        Publisher.LOGGER.info("Pushing branch ${target.branch} to ${target.remote} (${target.remoteRef})")
        val command = mutableListOf("git", "push", "--porcelain")
        if (!target.hasUpstream) {
            command.add("--set-upstream")
        }
        command.add(target.remote)
        command.add("refs/heads/${target.branch}:${target.remoteRef}")
        val builder = ProcessBuilder(command)
            .directory(workingDirectory)
            .redirectErrorStream(true)
        builder.environment()["GIT_TERMINAL_PROMPT"] = "0"
        val githubToken = AppConfiguration.getGithubToken().trim()
        if (githubToken.isNotBlank()) {
            val username = AppConfiguration.getGithubUsername().ifBlank { "x-access-token" }
            val credentials = Base64.getEncoder().encodeToString(
                "$username:$githubToken".toByteArray(StandardCharsets.UTF_8)
            )
            builder.environment()["GIT_CONFIG_COUNT"] = "1"
            builder.environment()["GIT_CONFIG_KEY_0"] = "http.https://github.com/.extraHeader"
            builder.environment()["GIT_CONFIG_VALUE_0"] = "Authorization: Basic $credentials"
        }
        val process = try {
            builder.start()
        } catch (e: IOException) {
            throw IllegalStateException("无法启动git命令，请确认已安装Git并加入PATH", e)
        }
        this.attachConsole(process)
        try {
        val output = StringBuffer()
        val reader = Thread({
            try {
                process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { input ->
                    while (true) {
                        val line = input.readLine() ?: break
                        output.appendLine(line)
                        this.logProcessLineLater(line)
                    }
                }
            } catch (e: IOException) {
                Publisher.LOGGER.warn("Failed to read git push output: ", e)
            }
        }, "Git Push Output").apply {
            this.isDaemon = true
            this.start()
        }
        while (process.isAlive) {
            if (this.stateHolder.cancel) {
                process.destroy()
                process.destroyForcibly()
                break
            }
            try {
                process.waitFor(200, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                process.destroyForcibly()
                Thread.currentThread().interrupt()
                break
            }
        }
        try {
            reader.join(2000)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        if (this.stateHolder.cancel) {
            return
        }
        val exitCode = try {
            process.exitValue()
        } catch (_: IllegalThreadStateException) {
            -1
        }
        if (exitCode != 0) {
            val rawDetail = output.toString().trim().stripTerminalControl()
            val detail = rawDetail.lowercase()
            val message = when {
                "could not read username" in detail ->
                    "认证失败，请配置github_token"

                "authentication failed" in detail ||
                        "bad credentials" in detail ||
                        "invalid username or password" in detail ->
                    "认证失败，Token无效或无权限"

                "could not resolve host" in detail ||
                        "name or service not known" in detail ->
                    "无法解析GitHub地址"

                "timed out" in detail || "timeout" in detail ->
                    "连接GitHub超时"

                "connection was reset" in detail ||
                        "connection reset" in detail ||
                        "recv failure" in detail ->
                    "连接被重置"

                "connection refused" in detail ||
                        "failed to connect" in detail ->
                    "无法连接GitHub服务器"

                "ssl" in detail || "certificate" in detail ->
                    "HTTPS证书验证失败"

                "non-fast-forward" in detail ||
                        "rejected" in detail ->
                    "推送被拒绝，远程分支有新提交"

                "repository not found" in detail ->
                    "远程仓库不存在或无权限"

                "permission denied (publickey)" in detail ->
                    "SSH认证失败"

                "proxy" in detail ->
                    "代理连接失败"

                else -> "git push失败（退出码$exitCode）"
            }
            val original = if (rawDetail.isBlank()) "" else "；\n$rawDetail"
            throw IllegalStateException("$message$original")
        }
        } finally {
            this.detachConsole()
        }
    }

    override fun onFileChooserUpdate() {
        if (this.stateHolder.workState != WorkStatus.READY) {
            this.reloadPending = true
            return
        }
        this.reloadPending = false
        val workingDirectory = AppConfiguration.getDefaultWorkingDirectory()
        val versions = listVersionBranches(workingDirectory.toPath())
        this.checkStates.clear()
        this.outgoingCommitCounts.clear()
        this.propertiesPanel.clear()
        var repositoryOpened = false
        try {
            Git.open(workingDirectory).use { git ->
                for (version in versions) {
                    this.outgoingCommitCounts[version] = countOutgoingCommits(git, version)
                }
            }
            repositoryOpened = true
        } catch (e: IOException) {
            Publisher.LOGGER.error("Cannot open Git repository: ${workingDirectory.absolutePath}", e)
            this.logError("无法打开Git仓库：${workingDirectory.absolutePath}")
        }
        for (version in versions) {
            val count = this.outgoingCommitCounts[version] ?: continue
            if (count > 0) {
                this.checkStates[version] = SimpleBooleanProperty(true)
            }
        }
        this.listView.clear()
        this.listView.addAll(versions)
        if (repositoryOpened) {
            this.logOutgoingBranches(versions)
        }
    }

    private fun logOutgoingBranches(versions: List<String>) {
        val branches = versions.filter { (this.outgoingCommitCounts[it] ?: 0) > 0 }
        if (branches.isEmpty()) {
            this.logMessage("未检测到有传出提交的分支")
        } else {
            this.logMessage("已自动勾选${branches.size}个有传出提交的分支：${branches.joinToString("、")}")
        }
    }

    fun isBusy(): Boolean {
        return this.stateHolder.workState != WorkStatus.READY
    }

    fun requestStop() {
        Publisher.LOGGER.info("Stopping push task")
        if (this.stateHolder.workState == WorkStatus.RUNNING) {
            this.stateHolder.changeWorkState(WorkStatus.STOPPING)
        } else {
            this.stateHolder.cancel = true
        }
    }

    private fun String.isChecked(): Boolean {
        return checkStates[this]?.value ?: false
    }

    private data class PushTarget(
        val branch: String,
        val remote: String,
        val remoteRef: String,
        val hasUpstream: Boolean
    )

}
