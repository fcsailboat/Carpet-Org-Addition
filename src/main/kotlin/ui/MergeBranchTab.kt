package ui

import AppConfiguration
import Publisher
import javafx.beans.property.BooleanProperty
import javafx.beans.property.SimpleBooleanProperty
import javafx.concurrent.Task
import javafx.concurrent.Worker
import javafx.geometry.Pos
import javafx.scene.control.*
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import org.eclipse.jgit.api.Git
import publish.Branch
import publish.MinecraftVersion
import util.startChildProcess
import java.io.IOException
import kotlin.jvm.optionals.getOrNull

class MergeBranchTab : SkeletonTab() {
    private val listView = WritableUniqueListView<Branch>()
    private val checkStates = HashMap<Branch, BooleanProperty>()
    private var git: Git? = null
    private val stateHolder = WorkStateHolder(WorkStatus.READY)
    private val runOptionGroup = ToggleGroup()
    private val mixinAudit = RadioButton("Mixin审查")
    private val runClient = RadioButton("启动客户端")
    private val runServer = RadioButton("启动服务端")
    private val noOperation = RadioButton("无操作")

    init {
        this.addCurrentProceed()
        this.addBranchList()
        this.addMergeButton()
        this.addRunOptions()
        this.addProgressBar("合并进度")
        this.stateHolder.addChangeListener {
            this.setProgressAnimationActive(it == WorkStatus.RUNNING)
        }
        this.onFileChooserUpdate()
    }

    private fun addRunOptions() {
        this.mixinAudit.toggleGroup = this.runOptionGroup
        this.runClient.toggleGroup = this.runOptionGroup
        this.runServer.toggleGroup = this.runOptionGroup
        this.noOperation.toggleGroup = this.runOptionGroup
        this.mixinAudit.isSelected = true
        for (option in listOf(this.mixinAudit, this.runClient, this.runServer, this.noOperation)) {
            option.styleClass.add("run-option")
            option.alignment = Pos.CENTER
            option.maxWidth = Double.MAX_VALUE
            HBox.setHgrow(option, Priority.ALWAYS)
        }
        val box = HBox(4.0)
        box.alignment = Pos.CENTER
        box.maxWidth = Double.MAX_VALUE
        box.children.addAll(this.mixinAudit, this.runClient, this.runServer, this.noOperation)
        this.leftBox.children.add(box)
        this.stateHolder.addChangeListener {
            val disabled = it != WorkStatus.READY
            this.mixinAudit.isDisable = disabled
            this.runClient.isDisable = disabled
            this.runServer.isDisable = disabled
            this.noOperation.isDisable = disabled
        }
    }

    private fun addMergeButton() {
        val box = HBox()
        val button = Button()
        button.styleClass.add("primary-button")
        this.stateHolder.addChangeValidator {
            if (it == WorkStatus.RUNNING) {
                if (this.isOrdered()) {
                    return@addChangeValidator true
                }
                val alert = Alert(Alert.AlertType.CONFIRMATION)
                alert.title = "分支未排序"
                alert.headerText = "已选择的分支尚未按版本排序，是否继续合并？"
                DialogStyler.apply(alert)
                val result = alert.showAndWait().getOrNull() ?: return@addChangeValidator false
                return@addChangeValidator result == ButtonType.OK
            }
            return@addChangeValidator true
        }
        this.stateHolder.addChangeListener {
            button.setDangerStyle(it == WorkStatus.RUNNING || it == WorkStatus.STOPPING)
            when (it) {
                WorkStatus.RUNNING -> this.markStatusRunning()
                WorkStatus.STOPPING -> this.markStatusStopping()
                else -> {}
            }
            when (it) {
                WorkStatus.READY -> button.text = "合并分支"
                WorkStatus.RUNNING -> button.text = "停止合并"
                WorkStatus.STOPPING -> button.text = "正在停止"
            }
        }
        this.stateHolder.addChangeValidator {
            if (it == WorkStatus.RUNNING && this.listView.toList().count { branch -> branch.isChecked() } < 2) {
                this.logWarning("至少需要选择两个版本！")
                return@addChangeValidator false
            }
            return@addChangeValidator true
        }
        this.stateHolder.addChangeListener {
            if (it == WorkStatus.RUNNING) {
                this.mergeBranch()
            }
        }
        this.stateHolder.addChangeListener {
            button.isDisable = it == WorkStatus.STOPPING
            this.stateHolder.cancel = it == WorkStatus.STOPPING
        }
        this.stateHolder.addChangeListener {
            if (it == WorkStatus.READY) {
                this.setCurrentProceed("当前状态", "合并未开始")
            }
        }
        button.onAction = {
            when (this.stateHolder.workState) {
                WorkStatus.READY -> this.stateHolder.changeWorkState(WorkStatus.RUNNING)
                WorkStatus.RUNNING -> this.stateHolder.changeWorkState(WorkStatus.STOPPING)
                else -> {}
            }
        }
        button.maxWidth = Double.MAX_VALUE
        HBox.setHgrow(button, Priority.ALWAYS)
        box.children.add(button)
        this.stateHolder.changeWorkState(WorkStatus.READY)
        this.leftBox.children.add(box)
    }

    private fun mergeBranch() {
        this.clearMessage()
        val branches = this.getCheckedBranches()
        val totals = branches.size
        val task = object : Task<Unit>() {
            override fun call() {
                updateProgress(0L, totals.toLong())
                for (index in 1 until totals) {
                    if (stateHolder.cancel) {
                        break
                    }
                    val prev = branches[index - 1]
                    val current = branches[index]
                    updateMessage("${current.name} <- ${prev.name}")
                    logEmptyMessage()
                    logDividingLineLater()
                    logMessageLater("正在将${prev.name}合并到${current.name}", scope = current.name)
                    val skipped = current.acceptMerge(prev) {
                        logMessageLater(it, scope = current.name)
                    }
                    if (skipped) {
                        when {
                            this@MergeBranchTab.mixinAudit.isSelected ->
                                logMessageLater("已跳过Mixin审查", scope = current.name)

                            this@MergeBranchTab.runClient.isSelected ->
                                logMessageLater("已跳过启动客户端", scope = current.name)

                            this@MergeBranchTab.runServer.isSelected ->
                                logMessageLater("已跳过启动服务端", scope = current.name)

                            else -> Unit
                        }
                    } else if (this@MergeBranchTab.mixinAudit.isSelected) {
                        val auditTarget = AppConfiguration.getMixinAuditTarget()
                        if (!this@MergeBranchTab.hasGradleTask(auditTarget.auditTask, current.name)) {
                            logMessageLater(
                                "未找到Mixin审查任务，改为启动${auditTarget.displayName}进行验证",
                                LogLevel.WARNING,
                                current.name
                            )
                            val fallbackExitCode = this@MergeBranchTab.runGradleTask(
                                auditTarget.fallbackTask,
                                current.name
                            )
                            if (fallbackExitCode != 0) {
                                throw IllegalStateException(
                                    "${auditTarget.displayName}回退启动异常终止，退出码：$fallbackExitCode"
                                )
                            }
                        } else {
                            logMessageLater(
                                "正在运行Mixin审查（${auditTarget.displayName}）",
                                scope = current.name
                            )
                            val auditExitCode = this@MergeBranchTab.runGradleTask(
                                auditTarget.auditTask,
                                current.name
                            )
                            if (auditExitCode != 0) {
                                throw IllegalStateException("Mixin审查失败，退出码：$auditExitCode")
                            }
                        }
                    } else if (this@MergeBranchTab.runClient.isSelected) {
                        logMessageLater("正在启动客户端", scope = current.name)
                        val exitCode = this@MergeBranchTab.runGradleTask("runClient", current.name)
                        if (exitCode != 0) {
                            throw IllegalStateException("客户端异常终止，退出码：$exitCode")
                        }
                    } else if (this@MergeBranchTab.runServer.isSelected) {
                        logMessageLater("正在启动服务端", scope = current.name)
                        val exitCode = this@MergeBranchTab.runGradleTask("runServer", current.name)
                        if (exitCode != 0) {
                            throw IllegalStateException("服务端异常终止，退出码：$exitCode")
                        }
                    }
                    updateProgress(index.toLong(), totals.toLong() - 1)
                }
            }
        }
        task.progressProperty().addListener { _, _, newValue ->
            this.setProgress(newValue.toDouble(), totals - 1)
        }
        task.messageProperty().addListener { _, _, newValue ->
            this.setCurrentProceed("当前状态", newValue)
        }
        task.addFinishedListener {
            try {
                when (it) {
                    Worker.State.SUCCEEDED -> {
                        if (this.stateHolder.cancel) {
                            this.logWarning("合并已被取消！")
                        } else {
                            this.logSuccess("合并完成！")
                        }
                    }

                    Worker.State.FAILED -> {
                        val e = task.exception
                        this.logError("错误: ${e?.asString()}")
                        this.logWarning("合并异常终止！")
                        Publisher.LOGGER.error("Cannot merge: ", e)
                    }

                    else -> {}
                }
            } finally {
                this.stateHolder.changeWorkState(WorkStatus.READY)
            }
        }
        Thread(task, "Merge Branch Worker").start()
    }

    private fun hasGradleTask(task: String, branch: String): Boolean {
        val directory = AppConfiguration.getDefaultWorkingDirectory()
        val javaVersion = AppConfiguration.getJavaDependVersion(branch)
        val javaPath = AppConfiguration.getJavaPath(javaVersion)
        val process = try {
            startChildProcess(
                listOf("gradlew", "-q", "help", "--task", task),
                directory,
                javaPath
            )
        } catch (e: Exception) {
            Publisher.LOGGER.warn("Cannot check Gradle task: $task", e)
            return false
        }
        return process.waitFor() == 0
    }

    private fun runGradleTask(task: String, branch: String): Int {
        val directory = AppConfiguration.getDefaultWorkingDirectory()
        val javaVersion = AppConfiguration.getJavaDependVersion(branch)
        val javaPath = AppConfiguration.getJavaPath(javaVersion)
        val process = startChildProcess(listOf("gradlew", task), directory, javaPath) { line ->
            logMessageLater(line, scope = branch)
        }
        val exitCode = process.waitFor()
        if (exitCode == 0) {
            logMessageLater("完成", scope = branch)
        }
        return exitCode
    }

    private fun isOrdered(): Boolean {
        val list = this.getCheckedBranches()
        for (i in 0 until list.size - 1) {
            val current = list[i]
            val next = list[i + 1]
            if (MinecraftVersion(current.name) >= MinecraftVersion(next.name)) {
                return false
            }
        }
        return true
    }

    private fun getCheckedBranches(): List<Branch> =
        this.listView.toList().stream().filter { branch -> branch.isChecked() }.toList()

    private fun addBranchList() {
        this.listView.sorter = { o1, o2 ->
            if (o1.isChecked() && !o2.isChecked()) {
                -1
            } else if (!o1.isChecked() && o2.isChecked()) {
                1
            } else {
                0
            }
        }
        this.listView.cellFactory = {
            SortableListCell(this.checkStates, { it.name }, {
                this.checkStates.entries.stream().filter { it.value.value }.count().toInt() - 1
            }).apply {
                this.checkBoxChangeListener = {
                    this@MergeBranchTab.listView.sort()
                }
                this.freeze(this@MergeBranchTab.stateHolder.workState != WorkStatus.READY)
                this@MergeBranchTab.stateHolder.addChangeListener {
                    this.freeze(it != WorkStatus.READY)
                }
            }
        }
        val button = Button("自动排序")
        button.onAction = { this.listView.sort { o1, o2 -> comparator(o1, o2) } }
        this.stateHolder.addChangeListener {
            val disable = it != WorkStatus.READY
            button.isDisable = disable
        }
        button.maxWidth = Double.MAX_VALUE
        this.listView.setPlaceholder("未找到可合并的版本分支，请检查设置中的工作目录")
        this.addListPanel("选择分支", this.listView, button)
    }

    private fun comparator(o1: Branch, o2: Branch): Int {
        if (o1.isChecked() && !o2.isChecked()) {
            return -1
        }
        if (!o1.isChecked() && o2.isChecked()) {
            return 1
        }
        if (o1.isChecked() && o2.isChecked()) {
            return MinecraftVersion(o1.name).compareTo(MinecraftVersion(o2.name))
        }
        return 0
    }

    fun isWorking(): Boolean {
        return this.stateHolder.workState != WorkStatus.READY
    }

    private fun Branch.isChecked(): Boolean {
        return checkStates[this]?.get() ?: false
    }

    override fun onFileChooserUpdate() {
        val workingDirectory = AppConfiguration.getDefaultWorkingDirectory()
        this.listView.clear()
        this.checkStates.clear()
        this.git?.close()
        this.git = null
        try {
            val repository = Git.open(workingDirectory)
            this.git = repository
            this.listView.addAll(Branch.listLocalBranch(repository))
        } catch (e: IOException) {
            this.listView.clear()
            Publisher.LOGGER.error("无法打开Git仓库：${workingDirectory.absolutePath}", e)
            this.logError("无法打开Git仓库：${workingDirectory.absolutePath}")
        }
        for (branch in this.listView) {
            if (branch.name in AppConfiguration.getDefaultSelectionVersions()) {
                val property = this.checkStates.getOrPut(branch) {
                    SimpleBooleanProperty(true)
                }
                property.value = true
            }
        }
        this.listView.sort { o1, o2 ->
            comparator(o1, o2)
        }
    }

    fun close() {
        this.git?.close()
        this.git = null
    }

    private enum class WorkStatus {
        READY,
        RUNNING,
        STOPPING
    }
}
