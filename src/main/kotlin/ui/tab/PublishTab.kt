package ui.tab

import Publisher
import config.AppConfiguration
import javafx.application.Platform
import javafx.concurrent.Task
import javafx.concurrent.Worker
import javafx.embed.swing.SwingFXUtils
import javafx.scene.control.*
import javafx.scene.image.Image
import javafx.scene.image.ImageView
import javafx.scene.input.TransferMode
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.stage.FileChooser
import publish.JarUploader
import publish.ModMetadata
import ui.CooldownOverlay
import ui.DialogStyler
import ui.UniqueListPane
import ui.WorkStateHolder
import util.archiveStagingFile
import util.revealInFileManager
import java.awt.image.BufferedImage
import java.io.File
import javax.swing.Icon
import javax.swing.filechooser.FileSystemView
import kotlin.jvm.optionals.getOrNull

class PublishTab : SkeletonTab(false, true) {
    private val listView = UniqueListPane<File>()
    private val fileIconCaches = HashMap<File, Image>()
    private val fileMetadataCaches = HashMap<File, ModMetadata>()
    private val stateHolder = WorkStateHolder(PublishStatus.READY)
    private val validators = ArrayList<() -> Boolean>()
    private var versionSupportPrepared = false
    private var versionSupportLoading = false
    private var reloadPending = false

    init {
        this.addCurrentProceed()
        this.addFileListPanel()
        this.addPublishButton()
        this.addProgressBar("进度")
        this.stateHolder.addChangeListener {
            this.setProgressAnimationActive(it == PublishStatus.RUNNING)
        }
        Platform.runLater {
            this.setDividerPosition(0.42)
        }
    }

    fun prepare() {
        if (this.versionSupportPrepared || this.versionSupportLoading) {
            return
        }
        val cached = AppConfiguration.readUnexpiredVersionCache()
        if (!cached.isNullOrEmpty()) {
            JarUploader.ensureVersionSupportLoaded()
            this.versionSupportPrepared = true
            return
        }
        this.loadVersionSupport()
    }

    fun reloadStaging() {
        if (this.stateHolder.workState != PublishStatus.READY) {
            this.reloadPending = true
            return
        }
        this.listView.clear()
        this.propertiesPanel.clear()
    }

    private fun loadVersionSupport() {
        if (this.versionSupportLoading) {
            return
        }
        this.versionSupportLoading = true
        Publisher.LOGGER.info("Loading Minecraft version support list")
        this.showLoadingOverlay("正在加载版本支持列表...")
        Thread({
            try {
                val versions = AppConfiguration.getVersionSupport()
                JarUploader.ensureVersionSupportLoaded()
                Platform.runLater {
                    this.versionSupportLoading = false
                    this.versionSupportPrepared = true
                    this.hideLoadingOverlay()
                    this.logSuccess("版本支持列表加载完成（${versions.size}个版本）")
                    Publisher.LOGGER.info("Minecraft version support list loaded (${versions.size} versions)")
                }
            } catch (e: Throwable) {
                Publisher.LOGGER.error("Failed to load game versions: ", e)
                Platform.runLater {
                    this.versionSupportLoading = false
                    this.showLoadingOverlayError("加载版本支持列表失败，请检查网络后重试") {
                        this.loadVersionSupport()
                    }
                    this.logError("加载版本支持列表失败：${e.asString()}")
                }
            }
        }, "Version Support Loader").apply {
            this.isDaemon = true
            this.start()
        }
    }

    private fun addPublishButton() {
        val box = HBox(8.0)
        val publishButton = Button("发布")
        publishButton.styleClass.add("primary-button")
        val cooldownButton = CooldownOverlay(publishButton)
        val cancelPublishButton = Button("取消发布")
        HBox.setHgrow(publishButton, Priority.ALWAYS)
        publishButton.maxWidth = Double.MAX_VALUE
        publishButton.onAction = {
            this.scrollLogsToLatest()
            when (this.stateHolder.workState) {
                PublishStatus.READY -> this.stateHolder.changeWorkState(PublishStatus.PENDING_CONFIRMATION)
                PublishStatus.PENDING_CONFIRMATION -> this.stateHolder.changeWorkState(PublishStatus.RUNNING)
                PublishStatus.RUNNING -> this.stateHolder.changeWorkState(PublishStatus.STOPPING)
                else -> {}
            }
        }
        this.stateHolder.addChangeValidator {
            if (it == PublishStatus.PENDING_CONFIRMATION) {
                if (!this.versionSupportPrepared) {
                    this.logWarning("版本支持列表尚未加载完成，请稍后重试！")
                    return@addChangeValidator false
                }
                this.listView.removeIf { file ->
                    !file.isFile
                }
                if (this.listView.isEmpty()) {
                    this.logWarning("未选择任何文件！")
                    return@addChangeValidator false
                }
            }
            return@addChangeValidator true
        }
        this.stateHolder.addChangeValidator {
            if (it == PublishStatus.RUNNING) {
                if (this.validateMods()) {
                    return@addChangeValidator true
                } else {
                    this.logWarning("取消发布！")
                    return@addChangeValidator false
                }
            }
            return@addChangeValidator true
        }
        this.stateHolder.addChangeListener {
            publishButton.isDisable = it == PublishStatus.STOPPING
            this.stateHolder.cancel = it == PublishStatus.STOPPING
        }
        this.stateHolder.addChangeListener {
            publishButton.setDangerStyle(it == PublishStatus.RUNNING || it == PublishStatus.STOPPING)
            when (it) {
                PublishStatus.RUNNING -> this.markStatusRunning()
                PublishStatus.STOPPING -> this.markStatusStopping()
                else -> {}
            }
            when (it) {
                PublishStatus.READY -> {
                    publishButton.text = "发布"
                }

                PublishStatus.PENDING_CONFIRMATION -> {
                    publishButton.text = "确认发布"
                }

                PublishStatus.RUNNING -> {
                    publishButton.text = "停止发布"
                }

                PublishStatus.STOPPING -> {
                    publishButton.text = "正在停止"
                }
            }
        }
        this.stateHolder.addChangeListener {
            if (it == PublishStatus.READY || it == PublishStatus.PENDING_CONFIRMATION) {
                this.setCurrentProceed("无")
            }
        }
        this.stateHolder.addChangeListener {
            if (it == PublishStatus.PENDING_CONFIRMATION) {
                val size = this.listView.size
                val length = size.toString().length
                for ((index, file) in this.listView.withIndex()) {
                    val metadata = this.getMetadata(file)
                    val difference = length - (index + 1).toString().length
                    val ordinal: String = if (difference == 0) {
                        (index + 1).toString()
                    } else {
                        "0".repeat(difference) + (index + 1).toString()
                    }
                    this.logMessage("${ordinal}. [${metadata.subtitle}]  /  ${metadata.gameVersions}")
                }
                this.logEmptyMessage()
                this.logMessage("确认将以上${size}个模组发布到Modrinth？")
            }
        }
        this.stateHolder.addChangeListener {
            if (it == PublishStatus.RUNNING) {
                this.publish()
            }
        }
        HBox.setHgrow(cancelPublishButton, Priority.ALWAYS)
        cancelPublishButton.onAction = {
            this.scrollLogsToLatest()
            this.stateHolder.changeWorkState(PublishStatus.READY)
        }
        cancelPublishButton.maxWidth = Double.MAX_VALUE
        this.stateHolder.addChangeListener {
            cancelPublishButton.isVisible = it == PublishStatus.PENDING_CONFIRMATION
            cancelPublishButton.isManaged = it == PublishStatus.PENDING_CONFIRMATION
        }
        this.stateHolder.addChangeListener {
            if (it == PublishStatus.PENDING_CONFIRMATION) {
                // 防止按下发布按钮后因误触而立即确认
                cooldownButton.startCooldown()
            } else if (it == PublishStatus.READY) {
                cooldownButton.finishCooldown()
            }
        }
        this.stateHolder.changeWorkState(PublishStatus.READY)
        this.registerModFileValidator()
        cooldownButton.maxWidth = Double.MAX_VALUE
        HBox.setHgrow(cooldownButton, Priority.ALWAYS)
        cancelPublishButton.prefWidth = 0.0
        cooldownButton.prefWidth = 0.0
        box.children.addAll(cancelPublishButton, cooldownButton)
        this.leftBox.children.add(box)
    }

    private fun registerModFileValidator() {
        this.validators.add {
            val version = this.getMetadata(this.listView[0]).version
            for (i in 1 until this.listView.size) {
                val file = this.listView[i]
                if (version != this.getMetadata(file).version) {
                    val alert = Alert(Alert.AlertType.ERROR)
                    alert.title = "拒绝发布！"
                    alert.headerText = "待发布模组版本不统一！"
                    DialogStyler.apply(alert)
                    alert.showAndWait()
                    return@add false
                }
            }
            return@add true
        }
        this.validators.add {
            val size = this.listView.size
            val versions = HashSet<List<String>>(size)
            for (i in 0 until size) {
                if (versions.add(this.getMetadata(this.listView[i]).gameVersions)) {
                    continue
                }
                val alert = Alert(Alert.AlertType.ERROR)
                alert.title = "拒绝发布！"
                alert.headerText = "待发布模组Minecraft支持版本重复！"
                DialogStyler.apply(alert)
                alert.showAndWait()
                return@add false
            }
            return@add true
        }
        this.validators.add {
            val maxSpan = this.listView.size * 1000L * 60
            var min = this.getMetadata(this.listView[0]).timestamp
            var max = this.getMetadata(this.listView[0]).timestamp
            for (i in 1 until this.listView.size) {
                val metadata = this.getMetadata(this.listView[i])
                val timestamp = metadata.timestamp
                if (timestamp < min) {
                    min = timestamp
                } else if (timestamp > max) {
                    max = timestamp
                }
                if (max - min > maxSpan) {
                    val alert = Alert(Alert.AlertType.CONFIRMATION)
                    alert.title = "确认发布。"
                    alert.headerText = "待发布模组构建时间跨度过大，确认是否发布。"
                    DialogStyler.apply(alert)
                    val result = alert.showAndWait().getOrNull() ?: return@add false
                    return@add result == ButtonType.OK
                }
            }
            return@add true
        }
    }

    private fun getMetadata(file: File): ModMetadata {
        return this.fileMetadataCaches.computeIfAbsent(file) {
            try {
                ModMetadata(it)
            } catch (e: Exception) {
                Publisher.LOGGER.warn("Failed to parse metadata for ${it.name}", e)
                ModMetadata(it, Unit)
            }
        }
    }

    private fun showFileProperties(metadata: ModMetadata) {
        this.propertiesPanel.show(
            listOf(
                "标题" to metadata.subtitle,
                "模组版本" to metadata.version,
                "游戏版本" to metadata.gameVersions.joinToString("、"),
                "构建时间" to metadata.getFormatTime(),
                "文件名称" to metadata.file.name,
                "文件大小" to String.format(
                    java.util.Locale.ROOT,
                    "%.2f MB",
                    metadata.file.length().toDouble() / 1024.0 / 1024.0
                ),
                "文件路径" to metadata.file.absolutePath
            )
        )
    }

    private fun publish() {
        val mods = this.listView.toList().map { this.getMetadata(it) }
        val totals = mods.size
        this.logMessage("开始发布${totals}个文件。")
        Publisher.LOGGER.info("Starting publish of $totals file(s)")
        val autoArchive = AppConfiguration.isAutoArchiveAfterPublish()
        val stagingRoot = if (autoArchive) AppConfiguration.getStaging() else null
        val archiveRoot = if (autoArchive) AppConfiguration.getArchive() else null
        val task = object : Task<Unit>() {
            override fun call() = AppConfiguration.withConfigSnapshot {
                updateProgress(0L, totals.toLong())
                for ((index, metadata) in mods.withIndex()) {
                    if (stateHolder.cancel) {
                        break
                    }
                    updateMessage(metadata.mcVersion.toString())
                    logDividingLineLater()
                    logMessageLater(
                        "开始发布${metadata.version}版本，游戏版本：${metadata.gameVersions}",
                        scope = metadata.mcVersion.toString()
                    )
                    val uploader = JarUploader(metadata) {
                        logMessageLater(it, scope = metadata.mcVersion.toString())
                    }
                    uploader.upload(true)
                    logDividingLineLater()
                    updateProgress(index.toLong() + 1L, totals.toLong())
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
                            this.logWarning("发布已停止！")
                            Publisher.LOGGER.warn("Publish cancelled")
                        } else {
                            this.archivePublishedFiles(
                                mods.map { metadata -> metadata.file },
                                autoArchive,
                                stagingRoot,
                                archiveRoot
                            )
                            this.logSuccess("发布完成！")
                            Publisher.LOGGER.info("Publish finished")
                        }
                    }

                    Worker.State.FAILED -> {
                        this.logError("发布中止！")
                        val e = task.exception
                        this.logError(e?.asString() ?: "未知错误")
                        Publisher.LOGGER.error("Publish failed", e)
                    }

                    else -> {}
                }
            } finally {
                this.stateHolder.changeWorkState(PublishStatus.READY)
                if (this.reloadPending) {
                    this.reloadPending = false
                    this.listView.clear()
                }
            }
        }
        this.startWorker(task, "Publish Worker")
    }

    private fun archivePublishedFiles(
        files: List<File>,
        autoArchive: Boolean,
        stagingRoot: File?,
        archiveRoot: File?
    ) {
        if (!autoArchive || stagingRoot == null || archiveRoot == null) {
            return
        }
        val stagingPath = stagingRoot.toPath()
        val archivePath = archiveRoot.toPath()
        if (stagingPath == archivePath) {
            this.logWarning("暂存区目录和归档目录相同，已跳过自动归档。")
            return
        }
        val archived = ArrayList<File>()
        for (file in files) {
            if (!file.isFile) {
                continue
            }
            if (!file.toPath().toAbsolutePath().normalize().startsWith(stagingPath)) {
                continue
            }
            try {
                archiveStagingFile(file, archiveRoot)
                archived.add(file)
            } catch (e: Exception) {
                this.logWarning("归档失败：${file.name}，${e.message}")
            }
        }
        for (file in archived) {
            this.listView.remove(file)
        }
        if (archived.isNotEmpty()) {
            this.logSuccess("已自动归档${archived.size}个暂存文件。")
        }
    }

    private fun validateMods(): Boolean {
        for (validator in this.validators) {
            if (validator()) {
                continue
            }
            return false
        }
        return true
    }

    private fun addFileListPanel() {
        this.listView.addListChangeListener { change ->
            while (change.next()) {
                val removed = change.removed
                this.fileIconCaches.entries.removeIf { entry -> entry.key in removed }
                this.fileMetadataCaches.entries.removeIf { entry -> entry.key in removed }
            }
        }
        this.listView.cellFactory = {
            object : ListCell<File>() {
                override fun updateItem(file: File?, empty: Boolean) {
                    super.updateItem(file, empty)
                    if (empty || file == null) {
                        text = null
                        graphic = null
                        tooltip = null
                    } else {
                        text = file.name
                        graphic = getFileIcon(file)
                        tooltip = Tooltip(file.name)
                    }
                }
            }
        }
        this.listView.selectionModel?.selectedItemProperty()?.addListener { _, _, newFile ->
            if (newFile != null && this.stateHolder.workState == PublishStatus.READY) {
                this.showFileProperties(this.getMetadata(newFile))
            } else {
                this.propertiesPanel.clear()
            }
        }
        this.listView.setOnDragOver { event ->
            if (event.gestureSource != this.listView && event.dragboard.hasFiles()) {
                val files = event.dragboard.files
                if (
                    files != null
                    && files.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }.size == files.size
                    && this.stateHolder.workState == PublishStatus.READY
                ) {
                    event.acceptTransferModes(TransferMode.COPY)
                }
            }
            event.consume()
        }
        this.listView.setOnDragDropped { event ->
            val dragboard = event.dragboard
            if (dragboard.hasFiles()) {
                this.listView.addAll(
                    dragboard.files
                        .filter { "sources" !in it.name }
                        .filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }
                        .filter { this.getMetadata(it).mcVersion.isValid() }
                )
                event.setDropCompleted(true)
            } else {
                event.setDropCompleted(false)
            }
            event.consume()
        }
        val removeItem = MenuItem("移除").apply {
            this.setOnAction {
                val files = listView.selectionModel?.selectedItems?.toList() ?: listOf()
                for (file in files) {
                    listView.remove(file)
                }
            }
        }
        this.stateHolder.addChangeListener {
            removeItem.isDisable = it != PublishStatus.READY
        }
        this.listView.addContextMenu(removeItem)
        this.listView.addContextMenu(MenuItem("打开文件所在位置").apply {
            this.setOnAction {
                val file = listView.selectionModel?.selectedItem
                if (file != null) {
                    revealInFileManager(file)
                }
            }
        })
        this.listView.selectionModel?.selectionMode = SelectionMode.MULTIPLE
        this.listView.sorter = { o1, o2 ->
            this.getMetadata(o1).compareTo(this.getMetadata(o2))
        }
        this.listView.setPlaceholder("暂无文件，可拖入.jar或点击“自动选择”")
        this.addListPanel("选择文件", this.listView, this.createFileListButtons())
    }

    private fun createFileListButtons(): HBox {
        val box = HBox(8.0)
        val clear = Button("清空")
        val autoSelect = Button("自动选择")
        val selection = Button("选择...")
        for (button in listOf(clear, autoSelect, selection)) {
            button.maxWidth = Double.MAX_VALUE
            HBox.setHgrow(button, Priority.ALWAYS)
        }
        autoSelect.tooltip = Tooltip("从暂存区选择全部.jar文件")
        clear.onAction = {
            this.listView.clear()
        }
        autoSelect.onAction = {
            this.scrollLogsToLatest()
            val files = AppConfiguration.getStaging().listFiles()
                ?.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }
                ?: listOf()
            this.listView.clear()
            if (files.isEmpty()) {
                this.logWarning("暂存区没有就绪文件！")
            } else {
                this.listView.addAll(files)
                this.logMessage("已自动选择${files.size}个就绪文件。")
            }
        }
        selection.onAction = {
            this.scrollLogsToLatest()
            val chooser = FileChooser().apply {
                title = "选择文件"
                initialDirectory = AppConfiguration.getStaging()
                extensionFilters.add(FileChooser.ExtensionFilter("Fabric模组(*.jar)", "*.jar"))
            }
            val selectedFiles = chooser.showOpenMultipleDialog(selection.scene.window)
            if (selectedFiles != null) {
                val jars = selectedFiles.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }
                if (jars.size != selectedFiles.size) {
                    this.logWarning("已忽略${selectedFiles.size - jars.size}个非.jar文件。")
                }
                this.listView.clear()
                this.listView.addAll(jars)
            }
        }
        this.stateHolder.addChangeListener {
            clear.isDisable = it != PublishStatus.READY
            autoSelect.isDisable = it != PublishStatus.READY
            selection.isDisable = it != PublishStatus.READY
        }
        box.children.addAll(clear, autoSelect, selection)
        return box
    }

    fun isBusy(): Boolean {
        return this.stateHolder.workState == PublishStatus.RUNNING ||
                this.stateHolder.workState == PublishStatus.STOPPING
    }

    fun requestStop() {
        Publisher.LOGGER.info("Stopping publish task")
        if (this.stateHolder.workState == PublishStatus.RUNNING) {
            this.stateHolder.changeWorkState(PublishStatus.STOPPING)
        } else {
            this.stateHolder.cancel = true
        }
    }

    private fun getFileIcon(file: File): ImageView {
        val image = this.fileIconCaches.computeIfAbsent(file) {
            val icon = FileSystemView.getFileSystemView().getSystemIcon(it, 32, 32)
            this.swingIconToJavaFXImage(icon)
        }
        return ImageView(image).apply {
            fitHeight = 16.0
            isPreserveRatio = true
            isSmooth = true
        }
    }

    private fun swingIconToJavaFXImage(icon: Icon): Image {
        val image = BufferedImage(icon.iconWidth, icon.iconHeight, BufferedImage.TYPE_INT_ARGB)
        val graphics2D = image.createGraphics()
        icon.paintIcon(null, graphics2D, 0, 0)
        graphics2D.dispose()
        return SwingFXUtils.toFXImage(image, null)
    }

    private enum class PublishStatus {
        READY,
        PENDING_CONFIRMATION,
        RUNNING,
        STOPPING
    }
}
