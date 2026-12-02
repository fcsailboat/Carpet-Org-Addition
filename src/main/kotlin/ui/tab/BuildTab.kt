package ui.tab

import Publisher
import build.BuildOperation
import build.JarBuilder
import config.AppConfiguration
import config.StagingConflictStrategy
import javafx.application.Platform
import javafx.beans.property.BooleanProperty
import javafx.beans.property.SimpleBooleanProperty
import javafx.collections.FXCollections
import javafx.concurrent.Task
import javafx.concurrent.Worker
import javafx.scene.Node
import javafx.scene.control.*
import javafx.scene.control.cell.CheckBoxListCell
import javafx.scene.input.KeyCode
import javafx.scene.input.KeyEvent
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.util.Callback
import javafx.util.StringConverter
import org.eclipse.jgit.api.Git
import ui.*
import util.GradleTaskRunner
import util.archiveStagingFile
import util.listVersionBranches
import util.readBranchDetails
import java.io.File
import java.nio.file.Path


class BuildTab : SkeletonTab(true, true) {
    private val listView = UniqueListPane<String>()
    private val checkStates = HashMap<String, BooleanProperty>()
    private val stateHolder = WorkStateHolder(WorkStatus.READY)
    private val operationBox = ComboBox(
        FXCollections.observableArrayList(BuildOperation.entries)
    )
    private var reloadPending = false
    private val skipTests = CheckBox("跳过单元测试").apply {
        this.isSelected = AppConfiguration.getDefaultSkipTests()
    }

    init {
        this.addCurrentProceed()
        this.addVersionList()
        this.installSelectionShortcuts()
        this.addOperationSelector()
        this.addStartButton()
        this.addSkipTestsCheckBox()
        this.addProgressBar("进度")
        this.stateHolder.addChangeListener {
            this.setProgressAnimationActive(it == WorkStatus.RUNNING)
        }
        this.onFileChooserUpdate()
    }

    private fun addSkipTestsCheckBox() {
        val box = HBox()
        box.children.add(this.skipTests)
        this.stateHolder.addChangeListener {
            this.updateSkipTestsState()
        }
        this.operationBox.valueProperty().addListener { _, _, _ ->
            this.updateSkipTestsState()
        }
        this.updateSkipTestsState()
        this.leftBox.children.add(box)
    }

    private fun updateSkipTestsState() {
        this.skipTests.isDisable = this.stateHolder.workState != WorkStatus.READY ||
                this.operationBox.value != BuildOperation.Build
    }

    private fun addVersionList() {
        this.listView.cellFactory = Callback<ListView<String>, ListCell<String>> {
            object : CheckBoxListCell<String>({ item ->
                checkStates.getOrPut(item) { SimpleBooleanProperty(false) }
            }) {
                override fun updateItem(item: String?, empty: Boolean) {
                    super.updateItem(item, empty)
                    tooltip = if (!empty && item != null) {
                        Tooltip("Java版本：${AppConfiguration.getJavaDependVersion(item)}")
                    } else {
                        null
                    }
                }
            }.apply {
                this.isDisable = stateHolder.workState != WorkStatus.READY
                stateHolder.addChangeListener {
                    this.isDisable = it != WorkStatus.READY
                }
            }
        }
        this.listView.setPlaceholder("未找到版本分支，请检查设置中的工作目录")
        this.listView.selectionModel?.selectedItemProperty()?.addListener { _, _, version ->
            this.showVersionProperties(version)
        }
        this.addListPanel("选择版本", this.listView)
    }

    private fun showVersionProperties(version: String?) {
        if (version == null) {
            this.propertiesPanel.clear()
            return
        }
        val rows = mutableListOf(
            "版本" to version,
            "Java版本" to AppConfiguration.getJavaDependVersion(version).toString()
        )
        val details = readBranchDetails(AppConfiguration.getDefaultWorkingDirectory().toPath(), version)
        if (details != null) {
            rows.add("最新提交" to "${details.commitId} ${details.commitMessage}".trim())
            rows.add("提交时间" to details.commitTime)
        }
        this.propertiesPanel.show(rows)
    }

    private fun addOperationSelector() {
        this.operationBox.converter = object : StringConverter<BuildOperation>() {
            override fun toString(operation: BuildOperation?): String {
                return operation?.displayName ?: ""
            }

            override fun fromString(string: String?): BuildOperation? {
                return BuildOperation.entries.firstOrNull { it.displayName == string }
            }
        }
        this.operationBox.value = BuildOperation.Build
        this.operationBox.maxWidth = Double.MAX_VALUE
        this.operationBox.tooltip = Tooltip("选择要执行的操作")
        val label = Label("操作")
        val box = HBox(8.0, label, this.operationBox)
        HBox.setHgrow(this.operationBox, Priority.ALWAYS)
        this.stateHolder.addChangeListener {
            this.operationBox.isDisable = it != WorkStatus.READY
        }
        this.leftBox.children.add(box)
    }

    override fun onFileChooserUpdate() {
        if (this.stateHolder.workState != WorkStatus.READY) {
            this.reloadPending = true
            return
        }
        val versions = listVersionBranches(AppConfiguration.getDefaultWorkingDirectory().toPath())
        checkStates.clear()
        this.propertiesPanel.clear()
        for (version in AppConfiguration.getDefaultSelectionVersions()) {
            checkStates[version] = SimpleBooleanProperty(true)
        }
        this.listView.clear()
        this.listView.addAll(versions)
    }

    private fun installSelectionShortcuts() {
        this.addEventFilter(KeyEvent.KEY_PRESSED) { event ->
            if (this.scene?.focusOwner is TextInputControl) {
                return@addEventFilter
            }
            if (!event.isControlDown) {
                return@addEventFilter
            }
            val clearAll = event.code == KeyCode.A && event.isShiftDown
            val selectAll = event.code == KeyCode.A && !event.isShiftDown
            val invert = event.code == KeyCode.I && !event.isShiftDown
            if (!clearAll && !selectAll && !invert) {
                return@addEventFilter
            }
            if (this.stateHolder.workState == WorkStatus.READY) {
                when {
                    clearAll -> this.setAllVersionsSelected(false)
                    selectAll -> this.setAllVersionsSelected(true)
                    else -> this.invertVersionSelection()
                }
            }
            event.consume()
        }
    }

    private fun setAllVersionsSelected(selected: Boolean) {
        for (version in this.listView.toList()) {
            this.checkStates.getOrPut(version) { SimpleBooleanProperty(false) }.value = selected
        }
    }

    private fun invertVersionSelection() {
        for (version in this.listView.toList()) {
            val property = this.checkStates.getOrPut(version) { SimpleBooleanProperty(false) }
            property.value = !property.value
        }
    }

    private fun addStartButton() {
        val box = HBox()
        val button = Button()
        button.styleClass.add("primary-button")
        fun updateText() {
            button.text = this.startButtonText(this.stateHolder.workState)
        }
        box.children.add(button)
        HBox.setHgrow(button, Priority.ALWAYS)
        button.maxWidth = Double.MAX_VALUE
        this.stateHolder.addChangeListener {
            button.isDisable = it == WorkStatus.STOPPING
        }
        this.stateHolder.addChangeListener {
            if (it == WorkStatus.READY) {
                this.setCurrentProceed("无")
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
            updateText()
        }
        this.stateHolder.changeWorkState(WorkStatus.READY)
        updateText()
        button.setOnAction {
            this.scrollLogsToLatest()
            when (this.stateHolder.workState) {
                WorkStatus.RUNNING -> this.stateHolder.changeWorkState(WorkStatus.STOPPING)
                WorkStatus.READY -> this.startTask()
                else -> {}
            }
        }
        this.leftBox.children.add(box)
    }

    private fun startButtonText(state: WorkStatus): String {
        return when (state) {
            WorkStatus.READY -> "开始"
            WorkStatus.RUNNING -> "停止"
            WorkStatus.STOPPING -> "正在停止..."
        }
    }

    private fun startTask() {
        val operation = this.operationBox.value ?: BuildOperation.Build
        val gradleTask = when (operation) {
            is BuildOperation.Build -> null
            is BuildOperation.GradleTask -> operation
        }
        val list = this.listView.toList().filter { it.isChecked() }.reversed()
        if (list.isEmpty()) {
            this.logWarning("未选择任何版本！")
            return
        }
        if (gradleTask == null) {
            val stagingReady = try {
                this.handleStaging()
            } catch (e: Exception) {
                this.logError("暂存区处理失败：${e.asString()}")
                false
            }
            if (!stagingReady) {
                return
            }
        }
        this.stateHolder.changeWorkState(WorkStatus.RUNNING)
        this.stateHolder.cancel = false
        val totals = list.size
        this.logMessage("开始执行${operation.displayName}，共${totals}个版本")
        Publisher.LOGGER.info(
            "Starting ${operation.logName} for $totals version(s): ${list.joinToString()}"
        )
        val skipTests = this.skipTests.isSelected
        val task = object : Task<Unit>() {
            override fun call() {
                AppConfiguration.withConfigSnapshot {
                    updateProgress(0L, totals.toLong())
                    val workingDirectory = AppConfiguration.getDefaultWorkingDirectory()
                    if (gradleTask == null) {
                        Git.open(workingDirectory).use { git ->
                            for ((index, version) in list.withIndex()) {
                                if (stateHolder.cancel) {
                                    break
                                }
                                updateMessage(version)
                                logEmptyMessage()
                                logDividingLineLater()
                                val builder = JarBuilder(
                                    git,
                                    workingDirectory,
                                    version,
                                    skipTests,
                                    { logMessageLater(it, scope = version) },
                                    { logProcessLineLater(it) },
                                    { process -> this@BuildTab.attachConsole(process) }
                                )
                                try {
                                    builder.run()
                                } finally {
                                    this@BuildTab.detachConsole()
                                }
                                updateProgress(index.toLong() + 1, totals.toLong())
                            }
                        }
                        return@withConfigSnapshot
                    }
                    val originalBranch = try {
                        Git.open(workingDirectory).use { it.repository.branch }
                    } catch (e: Exception) {
                        throw IllegalStateException("无法读取当前分支", e)
                    }
                    try {
                        for ((index, version) in list.withIndex()) {
                            if (stateHolder.cancel) {
                                break
                            }
                            updateMessage(version)
                            logEmptyMessage()
                            logDividingLineLater()
                            logMessageLater("正在切换到${version}分支", scope = version)
                            Git.open(workingDirectory).use { git ->
                                git.checkout().setName(version).call()
                            }
                            logMessageLater("已切换到${version}分支", scope = version)
                            val exitCode = if (gradleTask.isAudit) {
                                this@BuildTab.runAudit(gradleTask, version)
                            } else {
                                this@BuildTab.runGradleTask(gradleTask.taskName, version)
                            }
                            if (exitCode == null) {
                                break
                            }
                            if (exitCode != 0) {
                                throw IllegalStateException("${operation.displayName}异常终止，退出码：$exitCode")
                            }
                            updateProgress(index.toLong() + 1, totals.toLong())
                        }
                    } finally {
                        if (AppConfiguration.isRestoreBranchAfterTest()) {
                            if (originalBranch == null) {
                                logMessageLater("原工作区不在分支上，无法恢复", LogSeverity.WARNING)
                            } else {
                                this@BuildTab.restoreBranch(workingDirectory, originalBranch)
                            }
                        }
                    }
                }
            }
        }
        task.progressProperty().addListener { _, _, newValue ->
            this.setProgress(newValue.toDouble(), totals)
        }
        task.messageProperty().addListener { _, _, newValue ->
            this.setCurrentProceed(newValue)
        }
        task.addFinishedListener {
            try {
                when (it) {
                    Worker.State.SUCCEEDED -> {
                        if (this.stateHolder.cancel) {
                            this.logWarning("任务已停止！")
                            Publisher.LOGGER.warn("${operation.logName} stopped")
                        } else {
                            this.logSuccess(this.successMessage(operation))
                            Publisher.LOGGER.info("${operation.logName} finished")
                        }
                    }

                    Worker.State.FAILED -> {
                        this.logError(task.exception?.asString() ?: "未知错误")
                        Publisher.LOGGER.error("${operation.logName} failed", task.exception)
                    }

                    else -> {}
                }
            } finally {
                this.stateHolder.changeWorkState(WorkStatus.READY)
                if (this.reloadPending) {
                    this.reloadPending = false
                    this.onFileChooserUpdate()
                }
            }
        }
        this.startWorker(task, "Build Worker")
    }

    private fun successMessage(operation: BuildOperation): String {
        return when (operation) {
            BuildOperation.Build -> "构建完成！"
            BuildOperation.GradleTask.MixinAuditClient,
            BuildOperation.GradleTask.MixinAuditServer -> "Mixin审查完成！"

            BuildOperation.GradleTask.RunClient -> "客户端测试完成！"
            BuildOperation.GradleTask.RunServer -> "服务端测试完成！"
        }
    }

    private fun runAudit(operation: BuildOperation.GradleTask, version: String): Int? {
        val auditTask = operation.taskName
        if (!this.hasGradleTask(auditTask, version)) {
            throw IllegalStateException("未找到${operation.displayName}任务：$auditTask")
        }
        this.logMessageLater("正在执行${operation.displayName}", scope = version)
        val exitCode = this.runGradleTask(auditTask, version)
        if (exitCode != null && exitCode != 0) {
            throw IllegalStateException("${operation.displayName}失败，退出码：$exitCode")
        }
        return exitCode
    }

    private fun hasGradleTask(task: String, version: String): Boolean {
        return GradleTaskRunner.exists(
            AppConfiguration.getDefaultWorkingDirectory(),
            this.javaPath(version),
            task
        )
    }

    private fun runGradleTask(task: String, version: String): Int? {
        return try {
            val exitCode = GradleTaskRunner.run(
                workingDirectory = AppConfiguration.getDefaultWorkingDirectory(),
                javaPath = this.javaPath(version),
                task = task,
                logger = { line -> this.logProcessLineLater(line) },
                isCancelled = { this.stateHolder.cancel },
                noDaemon = task == "runServer",
                onStarted = { process -> this.attachConsole(process) }
            )
            if (exitCode == 0) {
                this.logMessageLater("完成", scope = version)
            }
            exitCode
        } finally {
            this.detachConsole()
        }
    }

    private fun javaPath(version: String): Path {
        val javaVersion = AppConfiguration.getJavaDependVersion(version)
        return AppConfiguration.getJavaPath(javaVersion)
    }

    private fun restoreBranch(workingDirectory: File, branch: String) {
        try {
            Git.open(workingDirectory).use { git ->
                if (git.repository.branch == branch) {
                    return
                }
                logMessageLater("正在恢复原分支：$branch")
                git.checkout().setName(branch).call()
                logMessageLater("已恢复原分支：$branch")
                Publisher.LOGGER.info("Restored branch $branch")
            }
        } catch (e: Exception) {
            logMessageLater("恢复原分支失败：${e.message}", LogSeverity.ERROR)
            Publisher.LOGGER.error("Cannot restore branch: ", e)
        }
    }

    private fun handleStaging(): Boolean {
        val files = AppConfiguration.getStaging().listFiles()
        if (files == null || files.isEmpty()) {
            return true
        }
        when (AppConfiguration.getStagingConflictStrategy()) {
            StagingConflictStrategy.ARCHIVE_STAGING_FILES -> {
                if (AppConfiguration.getStaging().toPath() == AppConfiguration.getArchive().toPath()) {
                    this.logError("暂存区目录和归档目录相同，无法自动归档。")
                    return false
                }
                files.forEach { archiveStagingFile(it) }
                this.logSuccess("已自动归档${files.size}个暂存文件。")
                return true
            }

            StagingConflictStrategy.IGNORE_STAGING_FILES -> {
                this.logMessage("已忽略暂存区文件。")
                return true
            }

            StagingConflictStrategy.ASK_EVERY_TIME -> Unit
        }
        val alert = Alert(Alert.AlertType.WARNING).apply {
            this.dialogPane = object : DialogPane() {
                override fun createButtonBar(): Node {
                    return super.createButtonBar().apply {
                        if (this is ButtonBar) {
                            this.buttonOrder = ButtonBar.BUTTON_ORDER_NONE
                        }
                    }
                }
            }
        }
        alert.title = "暂存区非空"
        alert.headerText = "暂存区存在${files.size}个文件等待处理。"
        alert.buttonTypes.setAll(CANCEL_BUTTON, IGNORE_BUTTON, ARCHIVE_BUTTON)
        (alert.dialogPane.lookupButton(ARCHIVE_BUTTON) as? Button)?.isDefaultButton = true
        (alert.dialogPane.lookupButton(CANCEL_BUTTON) as? Button)?.isCancelButton = true
        Platform.runLater {
            alert.dialogPane.lookupButton(ARCHIVE_BUTTON)?.requestFocus()
        }
        DialogStyler.apply(alert)
        val result: ButtonType? = alert.showAndWait().orElse(null)
        return when (result) {

            IGNORE_BUTTON -> {
                this.logMessage("已忽略暂存区文件。")
                true
            }

            ARCHIVE_BUTTON -> {
                files.forEach { archiveStagingFile(it) }
                this.logSuccess("已归档暂存区文件。")
                true
            }

            else -> {
                this.logWarning("取消操作！")
                false
            }
        }
    }

    fun reloadSettings() {
        this.skipTests.isSelected = AppConfiguration.getDefaultSkipTests()
    }

    fun isBusy(): Boolean {
        return this.stateHolder.workState != WorkStatus.READY
    }

    fun requestStop() {
        Publisher.LOGGER.info("Stopping build task")
        if (this.stateHolder.workState == WorkStatus.RUNNING) {
            this.stateHolder.changeWorkState(WorkStatus.STOPPING)
        } else {
            this.stateHolder.cancel = true
        }
    }

    private fun String.isChecked(): Boolean {
        return checkStates[this]?.value ?: false
    }

    private companion object {
        private val CANCEL_BUTTON = ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE)
        private val IGNORE_BUTTON = ButtonType("忽略", ButtonBar.ButtonData.OTHER)
        private val ARCHIVE_BUTTON = ButtonType("归档", ButtonBar.ButtonData.OK_DONE)
    }
}