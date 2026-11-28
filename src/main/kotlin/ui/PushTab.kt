package ui

import AppConfiguration
import Publisher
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
import util.countOutgoingCommits
import util.listVersion
import java.io.IOException

class PushTab : SkeletonTab() {
    private val listView = WritableUniqueListView<String>()
    private val checkStates = HashMap<String, BooleanProperty>()
    private val outgoingCommitCounts = HashMap<String, Int?>()
    private val stateHolder = WorkStateHolder(WorkStatus.READY)

    init {
        this.addCurrentProceed()
        this.addVersionList()
        this.addStartButton()
        this.addProgressBar("推送进度")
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
        refreshButton.onAction = { this.onFileChooserUpdate() }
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
            when (this.stateHolder.workState) {
                WorkStatus.RUNNING -> this.stateHolder.changeWorkState(WorkStatus.STOPPING)
                WorkStatus.READY -> this.startPushTask()
                else -> {}
            }
        }
        this.leftBox.children.add(box)
    }

    private fun startPushTask() {
        val list = this.listView.toList().stream().filter { it.isChecked() }.toList().reversed()
        if (list.isEmpty()) {
            this.logWarning("未选择任何分支！")
            return
        }
        this.stateHolder.changeWorkState(WorkStatus.RUNNING)
        this.stateHolder.cancel = false
        this.clearMessage()
        this.logMessage("开始推送${list.size}个分支：${list.joinToString("、")}")
        val totals = list.size
        val task = object : Task<Unit>() {
            override fun call() {
                updateProgress(0L, totals.toLong())
                for ((index, version) in list.withIndex()) {
                    if (stateHolder.cancel) {
                        break
                    }
                    updateMessage(version)
                    logEmptyMessage()
                    logDividingLineLater()
                    logMessageLater("正在推送分支：$version [${index + 1}/$totals]", scope = version)
                    // TODO 替换为实际推送
                    Thread.sleep(3000L)
                    if (stateHolder.cancel) {
                        break
                    }
                    logMessageLater("已推送分支：$version", LogLevel.SUCCESS, version)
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
                        } else {
                            this.logSuccess("推送完成！")
                        }
                    }

                    Worker.State.FAILED -> {
                        this.logError("推送中止！")
                        val e = task.exception
                        this.logError("错误：${e?.asString()}")
                        Publisher.LOGGER.error("Cannot push: ", e)
                    }

                    else -> {}
                }
            } finally {
                this.stateHolder.changeWorkState(WorkStatus.READY)
            }
        }
        Thread(task, "Push Worker").start()
    }

    override fun onFileChooserUpdate() {
        val workingDirectory = AppConfiguration.getDefaultWorkingDirectory()
        val versions = listVersion(workingDirectory.toPath())
        this.checkStates.clear()
        this.outgoingCommitCounts.clear()
        var repositoryOpened = false
        try {
            Git.open(workingDirectory).use { git ->
                for (version in versions) {
                    this.outgoingCommitCounts[version] = countOutgoingCommits(git, version)
                }
            }
            repositoryOpened = true
        } catch (e: IOException) {
            Publisher.LOGGER.error("无法打开Git仓库：${workingDirectory.absolutePath}", e)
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

    fun isWorking(): Boolean {
        return this.stateHolder.workState != WorkStatus.READY
    }

    private fun String.isChecked(): Boolean {
        return checkStates[this]?.value ?: false
    }

    private enum class WorkStatus {
        READY,
        RUNNING,
        STOPPING
    }
}
