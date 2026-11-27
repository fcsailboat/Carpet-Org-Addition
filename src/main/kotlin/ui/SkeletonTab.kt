package ui

import AppConfiguration
import javafx.application.Platform
import javafx.concurrent.Task
import javafx.concurrent.Worker
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.Node
import javafx.scene.control.*
import javafx.scene.layout.*
import javafx.stage.DirectoryChooser
import java.text.DecimalFormat

abstract class SkeletonTab : VBox() {
    protected val leftBox = VBox(8.0)
    protected val rightBox = VBox(8.0)
    private val progressBar = ProgressBar()
    private val progressBarLabel = Label()
    protected val folderPathField = TextField()
    protected val fileBrowseButton = Button("浏览...")
    private val splitPane = SplitPane()
    private val proceeding = Label()
    private val messageArea = TextArea()

    init {
        this.leftBox.padding = Insets(12.0, 10.0, 12.0, 12.0)
        this.rightBox.padding = Insets(12.0, 12.0, 12.0, 10.0)
        this.leftBox.styleClass.add("sidebar")
        this.rightBox.styleClass.add("content-pane")
        this.splitPane.items.addAll(this.leftBox, this.rightBox)
        this.setDividerPosition(0.35)
        setVgrow(this.splitPane, Priority.ALWAYS)
        this.children.add(this.splitPane)
        this.addMessagePanel()
    }

    private fun addMessagePanel() {
        val pane = TitledPane("详细信息", this.messageArea)
        pane.styleClass.add("message-panel")
        this.messageArea.isEditable = false
        this.messageArea.styleClass.add("message-area")
        pane.isCollapsible = false
        pane.isAnimated = false
        pane.maxHeight = Double.MAX_VALUE
        this.rightBox.children.add(pane)
        setVgrow(pane, Priority.ALWAYS)
    }

    protected fun addCurrentProceed() {
        this.proceeding.maxWidth = Double.MAX_VALUE
        this.proceeding.styleClass.add("status-label")
        this.rightBox.children.add(this.proceeding)
    }

    protected fun addFileChooser() {
        val box = HBox(8.0)
        box.alignment = Pos.CENTER_LEFT
        box.maxWidth = Double.MAX_VALUE
        box.maxHeight = 34.0
        this.folderPathField.apply {
            isEditable = false
            styleClass.add("path-field")
            maxWidth = Double.MAX_VALUE
            maxHeight = 34.0
            text = AppConfiguration.getDefaultWorkingDirectory().absolutePath
            onFileChooserUpdate()
        }
        this.fileBrowseButton.setOnAction {
            val chooser = DirectoryChooser().apply {
                title = "选择目录"
                initialDirectory = AppConfiguration.getDefaultWorkingDirectory()
            }
            val selectedDir = chooser.showDialog(this.fileBrowseButton.scene.window)
            if (selectedDir != null) {
                this.folderPathField.text = selectedDir.absolutePath
                onFileChooserUpdate()
            }
        }
        box.children.addAll(this.folderPathField, this.fileBrowseButton)
        this.folderPathField.maxWidth = Double.MAX_VALUE
        HBox.setHgrow(this.folderPathField, Priority.ALWAYS)
        this.leftBox.children.add(box)
    }

    protected fun addProgressBar(title: String) {
        val titleLabel = Label(title)
        titleLabel.styleClass.add("progress-title")
        titleLabel.maxWidth = Double.MAX_VALUE
        val stack = StackPane(this.progressBar, this.progressBarLabel)
        stack.alignment = Pos.CENTER
        stack.maxWidth = Double.MAX_VALUE
        this.progressBar.maxWidth = Double.MAX_VALUE
        this.progressBar.prefHeight = 20.0
        this.progressBarLabel.styleClass.add("progress-label")
        val box = VBox(3.0)
        box.maxWidth = Double.MAX_VALUE
        box.children.addAll(titleLabel, stack)
        this.leftBox.children.add(box)
        this.setProgress(0.0, 0)
    }

    protected fun addListPanel(title: String, list: Node, action: Node? = null) {
        val content = VBox(6.0)
        content.styleClass.add("list-card-content")
        content.maxWidth = Double.MAX_VALUE
        content.maxHeight = Double.MAX_VALUE
        setVgrow(list, Priority.ALWAYS)
        if (list is Region) {
            list.prefHeight = 260.0
            list.maxWidth = Double.MAX_VALUE
            list.maxHeight = Double.MAX_VALUE
        }
        content.children.add(list)
        if (action != null) {
            if (action is Region) {
                action.maxWidth = Double.MAX_VALUE
            }
            setMargin(action, Insets(6.0))
            content.children.add(action)
        }
        val titleLabel = Label(title)
        titleLabel.styleClass.add("list-card-title")
        titleLabel.maxWidth = Double.MAX_VALUE
        titleLabel.alignment = Pos.CENTER_LEFT
        val card = VBox()
        card.styleClass.add("list-card")
        card.maxWidth = Double.MAX_VALUE
        card.maxHeight = Double.MAX_VALUE
        card.prefHeight = 320.0
        card.children.addAll(titleLabel, content)
        setVgrow(content, Priority.ALWAYS)
        setVgrow(card, Priority.ALWAYS)
        this.leftBox.children.add(card)
    }

    protected fun setDividerPosition(value: Double) {
        this.splitPane.setDividerPositions(*doubleArrayOf(value))
    }

    protected open fun onFileChooserUpdate() {
    }

    protected fun logMessage(message: String) {
        if (Platform.isFxApplicationThread()) {
            this.messageArea.appendText("${message}\n")
            this.messageArea.end()
        } else {
            Platform.runLater {
                logMessage(message)
            }
        }
    }

    protected fun logMessageLater(message: String) {
        Platform.runLater {
            logMessage(message)
        }
    }

    protected fun logDividingLineLater() {
        this.logMessageLater("-".repeat(70))
    }

    protected fun clearMessage() {
        if (Platform.isFxApplicationThread()) {
            this.messageArea.clear()
        } else {
            Platform.runLater {
                clearMessage()
            }
        }
    }

    protected fun logEmptyMessage() {
        this.logMessage("")
    }

    protected fun setProgress(progress: Double, max: Int) {
        if (max == 0) {
            this.progressBar.progress = 0.0
            this.progressBarLabel.text = "0%"
        } else {
            this.progressBar.progress = progress
            this.progressBarLabel.text = "${FORMATTER.format(100 * progress)}% [${(progress * max).toInt()}/$max]"
        }
    }

    protected fun Task<Unit>.addFinishedListener(listener: (Worker.State) -> Unit) {
        this.stateProperty().addListener { _, _, newValue ->
            when (newValue) {
                Worker.State.SUCCEEDED, Worker.State.CANCELLED, Worker.State.FAILED -> {
                    listener(newValue)
                }

                else -> {}
            }
        }
    }

    protected fun setCurrentProceed(left: String, right: String) {
        this.proceeding.text = "$left：$right"
    }

    protected fun setCurrentProceed(right: String) {
        this.setCurrentProceed("当前版本", right)
    }

    protected fun Throwable.asString(): String {
        if (this.message == null) {
            return this.javaClass.simpleName
        }
        return "${this.javaClass.simpleName}: ${this.message}"
    }

    companion object {
        val FORMATTER = DecimalFormat("#.##")
    }
}
