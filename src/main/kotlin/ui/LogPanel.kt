package ui

import javafx.application.Platform
import javafx.beans.binding.Bindings
import javafx.collections.FXCollections
import javafx.collections.ListChangeListener
import javafx.collections.ObservableList
import javafx.geometry.Pos
import javafx.scene.control.*
import javafx.scene.input.Clipboard
import javafx.scene.input.ClipboardContent
import javafx.scene.input.KeyCode
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.VBox
import javafx.util.Callback
import java.time.format.DateTimeFormatter

class LogPanel : VBox(6.0) {
    private val entries: ObservableList<LogEntry> = FXCollections.observableArrayList()
    private val listView = ListView(this.entries)
    private val autoWrap = ToggleButton("自动换行")
    private val follow = ToggleButton("跟随")
    private val copyButton = Button("复制")
    private val clearButton = Button("清空")
    private val emptyPlaceholder = Label("暂无日志，开始一次操作后会显示在这里")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    init {
        this.styleClass.add("log-panel")
        this.maxWidth = Double.MAX_VALUE
        this.maxHeight = Double.MAX_VALUE
        val toolbar = this.buildToolbar()
        this.buildList()
        this.children.addAll(toolbar, this.listView)
        setVgrow(this.listView, Priority.ALWAYS)
        this.updateButtons()
    }

    fun append(entry: LogEntry) {
        if (this.entries.size >= MAX_ENTRIES) {
            this.entries.removeAt(0)
        }
        this.entries.add(entry)
        if (this.follow.isSelected) {
            this.scrollToBottom()
        }
    }

    fun clear() {
        this.entries.clear()
    }

    fun scrollToLatest() {
        this.follow.isSelected = true
        this.scrollToBottom()
    }

    private fun buildToolbar(): HBox {
        this.autoWrap.styleClass.add("log-toggle")
        this.autoWrap.isSelected = true
        this.autoWrap.tooltip = Tooltip("切换日志自动换行")
        this.autoWrap.selectedProperty().addListener { _, _, _ ->
            this.listView.refresh()
        }

        this.follow.styleClass.add("log-toggle")
        this.follow.isSelected = true
        this.follow.tooltip = Tooltip("新日志自动滚动到底部")
        this.follow.selectedProperty().addListener { _, _, selected ->
            if (selected) {
                this.scrollToBottom()
            }
        }

        val bottomButton = Button("↓")
        bottomButton.styleClass.add("log-button")
        bottomButton.tooltip = Tooltip("回到底部并继续跟随")
        bottomButton.setOnAction {
            this.follow.isSelected = true
            this.scrollToBottom()
        }

        this.copyButton.styleClass.add("log-button")
        this.copyButton.tooltip = Tooltip("复制全部日志")
        this.copyButton.setOnAction { this.copyEntries(this.entries) }

        this.clearButton.styleClass.add("log-button")
        this.clearButton.tooltip = Tooltip("清空日志")
        this.clearButton.setOnAction { this.clear() }

        val toolbar = HBox(
            6.0,
            this.autoWrap,
            this.follow,
            bottomButton,
            this.copyButton,
            this.clearButton
        )
        toolbar.alignment = Pos.CENTER_LEFT
        toolbar.styleClass.add("log-toolbar")
        toolbar.maxWidth = Double.MAX_VALUE
        return toolbar
    }

    private fun buildList() {
        this.listView.styleClass.add("log-list")
        this.listView.maxWidth = Double.MAX_VALUE
        this.listView.maxHeight = Double.MAX_VALUE
        this.listView.selectionModel.selectionMode = SelectionMode.MULTIPLE

        this.emptyPlaceholder.styleClass.add("log-placeholder")
        this.emptyPlaceholder.maxWidth = Double.MAX_VALUE
        this.emptyPlaceholder.alignment = Pos.CENTER
        this.emptyPlaceholder.isWrapText = true
        this.listView.placeholder = this.emptyPlaceholder

        val copySelected = MenuItem("复制选中")
        copySelected.setOnAction { this.copyEntries(this.listView.selectionModel.selectedItems) }
        val copyAll = MenuItem("复制全部")
        copyAll.setOnAction { this.copyEntries(this.entries) }
        val menu = ContextMenu(copySelected, copyAll)
        menu.setOnShowing {
            copySelected.isDisable = this.listView.selectionModel.selectedItems.isEmpty()
            copyAll.isDisable = this.entries.isEmpty()
        }
        this.listView.contextMenu = menu

        this.listView.cellFactory = Callback { _ -> LogCell() }
        this.listView.setOnScroll { event ->
            if (this.follow.isSelected && event.deltaY < 0.0) {
                this.follow.isSelected = false
            }
        }
        this.listView.setOnKeyPressed { event ->
            if (event.code == KeyCode.C && event.isControlDown) {
                this.copyEntries(this.listView.selectionModel.selectedItems)
                event.consume()
            }
        }
        this.entries.addListener(ListChangeListener { _ ->
            this.updateButtons()
        })
    }

    private fun updateButtons() {
        this.copyButton.isDisable = this.entries.isEmpty()
        this.clearButton.isDisable = this.entries.isEmpty()
    }

    private fun scrollToBottom() {
        Platform.runLater {
            if (this.entries.isNotEmpty()) {
                this.listView.scrollTo(this.entries.size - 1)
            }
        }
    }

    private fun copyEntries(entries: Iterable<LogEntry>) {
        val text = entries.joinToString("\n") { this.formatEntry(it) }
        this.copyText(text)
    }

    private fun copyText(text: String) {
        if (text.isBlank()) {
            return
        }
        val content = ClipboardContent()
        content.putString(text)
        Clipboard.getSystemClipboard().setContent(content)
    }

    private fun formatEntry(entry: LogEntry): String {
        return when (entry.type) {
            LogEntryType.SPACER -> ""
            LogEntryType.DIVIDER -> "-".repeat(70)
            LogEntryType.NORMAL -> {
                val scope = entry.scope?.let { "[$it] " } ?: ""
                "[${entry.time.format(this.timeFormatter)}] [${this.levelText(entry.severity)}] $scope${entry.message}"
            }
        }
    }

    private fun levelIcon(level: LogSeverity): String {
        return when (level) {
            LogSeverity.INFO -> "·"
            LogSeverity.SUCCESS -> "✓"
            LogSeverity.WARNING -> "!"
            LogSeverity.ERROR -> "✗"
        }
    }

    private fun levelText(level: LogSeverity): String {
        return when (level) {
            LogSeverity.INFO -> "信息"
            LogSeverity.SUCCESS -> "成功"
            LogSeverity.WARNING -> "警告"
            LogSeverity.ERROR -> "错误"
        }
    }

    private inner class LogCell : ListCell<LogEntry>() {
        private val timeLabel = Label()
        private val levelLabel = Label()
        private val scopeLabel = Label()
        private val messageLabel = Label()
        private val box = HBox(6.0, timeLabel, levelLabel, scopeLabel, messageLabel)
        private val dividerLine = Region()
        private val dividerBox = HBox(this.dividerLine)

        init {
            this.contentDisplay = ContentDisplay.GRAPHIC_ONLY
            this.styleClass.add("log-cell")
            this.timeLabel.styleClass.add("log-time")
            this.timeLabel.minWidth = 68.0
            this.timeLabel.alignment = Pos.TOP_RIGHT
            this.levelLabel.styleClass.add("log-level")
            this.levelLabel.minWidth = 16.0
            this.levelLabel.alignment = Pos.TOP_CENTER
            this.scopeLabel.styleClass.add("log-scope")
            this.scopeLabel.minWidth = USE_PREF_SIZE
            this.scopeLabel.maxWidth = USE_PREF_SIZE
            this.messageLabel.styleClass.add("log-message")
            val fixedWidth = 68.0 + 16.0 + 6.0 * 3 + 20.0
            val scopeWidth = Bindings.`when`(this.scopeLabel.visibleProperty())
                .then(this.scopeLabel.widthProperty())
                .otherwise(0.0)
            this.messageLabel.prefWidthProperty().bind(
                Bindings.max(
                    120.0,
                    this.widthProperty().subtract(fixedWidth).subtract(scopeWidth)
                )
            )
            this.messageLabel.maxWidth = Double.MAX_VALUE
            this.messageLabel.minWidth = 0.0
            this.box.alignment = Pos.TOP_LEFT
            this.box.prefWidthProperty().bind(Bindings.max(0.0, this.widthProperty().subtract(20.0)))
            this.box.maxWidthProperty().bind(Bindings.max(0.0, this.widthProperty().subtract(20.0)))
            this.box.minWidth = 0.0
            HBox.setHgrow(this.messageLabel, Priority.ALWAYS)

            this.dividerLine.styleClass.add("log-divider")
            this.dividerLine.minHeight = 1.0
            this.dividerLine.prefHeight = 1.0
            this.dividerLine.maxHeight = 1.0
            this.dividerBox.alignment = Pos.CENTER_LEFT
            this.dividerBox.maxWidth = Double.MAX_VALUE
            this.dividerBox.prefWidthProperty().bind(
                Bindings.max(120.0, this.widthProperty().subtract(24.0))
            )
            HBox.setHgrow(this.dividerLine, Priority.ALWAYS)
        }

        override fun updateItem(item: LogEntry?, empty: Boolean) {
            super.updateItem(item, empty)
            if (empty || item == null) {
                this.text = null
                this.graphic = null
                this.prefHeight = USE_COMPUTED_SIZE
                return
            }
            if (item.type == LogEntryType.SPACER) {
                this.text = null
                this.graphic = null
                this.prefHeight = 8.0
                return
            }
            if (item.type == LogEntryType.DIVIDER) {
                this.text = null
                this.graphic = this.dividerBox
                this.prefHeight = USE_COMPUTED_SIZE
                return
            }
            this.prefHeight = USE_COMPUTED_SIZE
            this.timeLabel.isVisible = true
            this.timeLabel.isManaged = true
            this.levelLabel.isVisible = true
            this.levelLabel.isManaged = true
            this.timeLabel.text = "[${item.time.format(this@LogPanel.timeFormatter)}]"
            this.levelLabel.text = this@LogPanel.levelIcon(item.severity)
            this.levelLabel.styleClass.removeAll(
                listOf(
                    "log-level-info",
                    "log-level-success",
                    "log-level-warning",
                    "log-level-error"
                )
            )
            this.levelLabel.styleClass.add("log-level-${item.severity.name.lowercase()}")
            if (item.scope == null) {
                this.scopeLabel.text = null
                this.scopeLabel.isVisible = false
                this.scopeLabel.isManaged = false
            } else {
                this.scopeLabel.text = item.scope
                this.scopeLabel.isVisible = true
                this.scopeLabel.isManaged = true
            }
            this.messageLabel.isWrapText = this@LogPanel.autoWrap.isSelected
            this.messageLabel.text = item.message
            this.messageLabel.tooltip = if (item.message.isBlank()) null else Tooltip(item.message)
            this.graphic = this.box
        }
    }

    companion object {
        private const val MAX_ENTRIES = 5000
    }
}
