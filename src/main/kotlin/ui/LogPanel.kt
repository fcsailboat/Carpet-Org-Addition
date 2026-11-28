package ui

import javafx.application.Platform
import javafx.beans.binding.Bindings
import javafx.collections.FXCollections
import javafx.collections.ListChangeListener
import javafx.collections.ObservableList
import javafx.collections.transformation.FilteredList
import javafx.geometry.Pos
import javafx.scene.control.*
import javafx.scene.input.Clipboard
import javafx.scene.input.ClipboardContent
import javafx.scene.input.KeyCode
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.VBox
import javafx.stage.FileChooser
import javafx.util.Callback
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.function.Predicate

class LogPanel : VBox(6.0) {
    private val entries: ObservableList<LogEntry> = FXCollections.observableArrayList()
    private val filtered = FilteredList(this.entries)
    private val listView = ListView(this.filtered)
    private val searchField = TextField()
    private val onlyErrors = ToggleButton("只看错误")
    private val follow = ToggleButton("跟随")
    private val copyButton = Button("复制")
    private val saveButton = Button("保存")
    private val clearButton = Button("清空")
    private val errorLabel = Label()
    private val errorBanner = HBox(8.0)
    private var lastError = ""
    private val emptyPlaceholder = Label("暂无日志，开始一次操作后会显示在这里")
    private val filteredPlaceholder = Label("没有匹配的日志")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    init {
        this.styleClass.add("log-panel")
        this.maxWidth = Double.MAX_VALUE
        this.maxHeight = Double.MAX_VALUE
        this.buildErrorBanner()
        val toolbar = this.buildToolbar()
        this.buildList()
        this.children.addAll(this.errorBanner, toolbar, this.listView)
        setVgrow(this.listView, Priority.ALWAYS)
        this.updateFilter()
        this.updateButtons()
    }

    fun append(entry: LogEntry) {
        if (this.entries.size >= MAX_ENTRIES) {
            this.entries.removeAt(0)
        }
        this.entries.add(entry)
        if (entry.level == LogLevel.ERROR) {
            this.showError(entry.message)
        }
        if (this.follow.isSelected && this.matches(entry)) {
            this.scrollToBottom()
        }
    }

    fun clear() {
        this.entries.clear()
        this.hideError()
        this.searchField.text = ""
        this.onlyErrors.isSelected = false
        this.updateFilter()
    }

    private fun buildErrorBanner() {
        val icon = Label("✗")
        icon.styleClass.add("error-icon")
        icon.minWidth = 14.0
        this.errorLabel.styleClass.add("error-text")
        this.errorLabel.maxWidth = Double.MAX_VALUE
        this.errorLabel.minWidth = 80.0
        this.errorLabel.isWrapText = true
        HBox.setHgrow(this.errorLabel, Priority.ALWAYS)
        val copy = Button("复制错误")
        copy.styleClass.add("error-button")
        copy.minWidth = USE_PREF_SIZE
        copy.setOnAction { this.copyText(this.lastError) }
        val close = Button("×")
        close.styleClass.add("error-close")
        close.minWidth = USE_PREF_SIZE
        close.setOnAction { this.hideError() }
        this.errorBanner.styleClass.add("error-banner")
        this.errorBanner.alignment = Pos.CENTER_LEFT
        this.errorBanner.maxWidth = Double.MAX_VALUE
        this.errorBanner.children.addAll(icon, this.errorLabel, copy, close)
        this.errorBanner.isVisible = false
        this.errorBanner.isManaged = false
    }

    private fun buildToolbar(): HBox {
        this.searchField.promptText = "搜索日志"
        this.searchField.styleClass.add("log-search")
        this.searchField.maxWidth = Double.MAX_VALUE
        HBox.setHgrow(this.searchField, Priority.ALWAYS)
        this.searchField.textProperty().addListener { _, _, _ -> this.updateFilter() }

        this.onlyErrors.styleClass.add("log-toggle")
        this.onlyErrors.tooltip = Tooltip("只显示错误级别的日志")
        this.onlyErrors.selectedProperty().addListener { _, _, _ -> this.updateFilter() }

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
        this.copyButton.tooltip = Tooltip("复制当前显示的日志")
        this.copyButton.setOnAction { this.copyEntries(this.filtered) }

        this.saveButton.styleClass.add("log-button")
        this.saveButton.tooltip = Tooltip("保存全部日志到文件")
        this.saveButton.setOnAction { this.saveLog() }

        this.clearButton.styleClass.add("log-button")
        this.clearButton.tooltip = Tooltip("清空日志")
        this.clearButton.setOnAction { this.clear() }

        val toolbar = HBox(
            6.0,
            this.searchField,
            this.onlyErrors,
            this.follow,
            bottomButton,
            this.copyButton,
            this.saveButton,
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
        this.filteredPlaceholder.styleClass.add("log-placeholder")
        this.filteredPlaceholder.maxWidth = Double.MAX_VALUE
        this.filteredPlaceholder.alignment = Pos.CENTER
        this.filteredPlaceholder.isWrapText = true
        this.listView.placeholder = this.emptyPlaceholder

        val copySelected = MenuItem("复制选中")
        copySelected.setOnAction { this.copyEntries(this.listView.selectionModel.selectedItems) }
        val copyAll = MenuItem("复制全部")
        copyAll.setOnAction { this.copyEntries(this.filtered) }
        val clearItem = MenuItem("清空日志")
        clearItem.setOnAction { this.clear() }
        val menu = ContextMenu(copySelected, copyAll, clearItem)
        menu.setOnShowing {
            copySelected.isDisable = this.listView.selectionModel.selectedItems.isEmpty()
            copyAll.isDisable = this.filtered.isEmpty()
            clearItem.isDisable = this.entries.isEmpty()
        }
        this.listView.contextMenu = menu

        this.listView.cellFactory =
            Callback { _ -> LogCell() }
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
            this.updatePlaceholder()
        })
        this.filtered.addListener(ListChangeListener { _ ->
            this.updateButtons()
            this.updatePlaceholder()
        })
    }

    private fun updateFilter() {
        val query = this.searchField.text.trim().lowercase()
        val errorsOnly = this.onlyErrors.isSelected
        this.filtered.predicate = Predicate { entry ->
            if (entry.level == LogLevel.SPACER || entry.level == LogLevel.DIVIDER) {
                !errorsOnly && query.isEmpty()
            } else {
                (!errorsOnly || entry.level == LogLevel.ERROR) &&
                        (query.isEmpty() ||
                                entry.message.lowercase().contains(query) ||
                                (entry.scope?.lowercase()?.contains(query) == true))
            }
        }
        this.updatePlaceholder()
        this.updateButtons()
        if (this.follow.isSelected) {
            this.scrollToBottom()
        }
    }

    private fun updatePlaceholder() {
        this.listView.placeholder =
            if (this.entries.isEmpty()) this.emptyPlaceholder else this.filteredPlaceholder
    }

    private fun updateButtons() {
        this.copyButton.isDisable = this.filtered.isEmpty()
        this.saveButton.isDisable = this.entries.isEmpty()
        this.clearButton.isDisable = this.entries.isEmpty()
    }

    private fun filterByScope(scope: String) {
        this.onlyErrors.isSelected = false
        this.searchField.text = scope
        this.searchField.requestFocus()
    }

    private fun matches(entry: LogEntry): Boolean {
        val predicate = this.filtered.predicate ?: return true
        return predicate.test(entry)
    }

    private fun scrollToBottom() {
        Platform.runLater {
            if (this.filtered.isNotEmpty()) {
                this.listView.scrollTo(this.filtered.size - 1)
            }
        }
    }

    private fun showError(message: String) {
        this.lastError = message.ifBlank { "发生未知错误" }
        this.errorLabel.text = this.lastError.lineSequence().firstOrNull().orEmpty()
        this.errorBanner.isVisible = true
        this.errorBanner.isManaged = true
    }

    private fun hideError() {
        this.errorBanner.isVisible = false
        this.errorBanner.isManaged = false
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

    private fun saveLog() {
        val window = this.scene?.window ?: return
        val directory = File("publisher/logs").absoluteFile
        directory.mkdirs()
        val chooser = FileChooser().apply {
            this.title = "保存详细信息"
            this.initialDirectory = directory
            this.initialFileName = "ui-log-${LocalDateTime.now().format(FILE_NAME_FORMAT)}.log"
            this.extensionFilters.add(FileChooser.ExtensionFilter("日志文件", "*.log"))
        }
        val file = chooser.showSaveDialog(window) ?: return
        try {
            Files.writeString(file.toPath(), this.buildSaveText(), StandardCharsets.UTF_8)
            this.append(LogEntry(LocalTime.now(), LogLevel.SUCCESS, null, "日志已保存：${file.absolutePath}"))
        } catch (e: IOException) {
            this.append(LogEntry(LocalTime.now(), LogLevel.ERROR, null, "保存日志失败：${e.message}"))
        }
    }

    private fun buildSaveText(): String {
        val builder = StringBuilder()
        builder.appendLine("# Publisher详细信息")
        builder.appendLine("# 保存时间：${LocalDateTime.now().format(DATE_TIME_FORMAT)}")
        builder.appendLine("# 条目数：${this.entries.size}")
        builder.appendLine()
        for (entry in this.entries) {
            builder.appendLine(this.formatEntry(entry))
        }
        return builder.toString()
    }

    private fun formatEntry(entry: LogEntry): String {
        return when (entry.level) {
            LogLevel.SPACER -> ""
            LogLevel.DIVIDER -> "-".repeat(70)
            else -> {
                val scope = entry.scope?.let { "[$it] " } ?: ""
                "[${entry.time.format(this.timeFormatter)}] [${this.levelText(entry.level)}] $scope${entry.message}"
            }
        }
    }

    private fun levelIcon(level: LogLevel): String {
        return when (level) {
            LogLevel.INFO -> "·"
            LogLevel.SUCCESS -> "✓"
            LogLevel.WARNING -> "!"
            LogLevel.ERROR -> "✗"
            else -> ""
        }
    }

    private fun levelText(level: LogLevel): String {
        return when (level) {
            LogLevel.INFO -> "信息"
            LogLevel.SUCCESS -> "成功"
            LogLevel.WARNING -> "警告"
            LogLevel.ERROR -> "错误"
            LogLevel.DIVIDER -> "分隔"
            LogLevel.SPACER -> ""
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
            this.timeLabel.minWidth = 58.0
            this.timeLabel.alignment = Pos.TOP_RIGHT
            this.levelLabel.styleClass.add("log-level")
            this.levelLabel.minWidth = 16.0
            this.levelLabel.alignment = Pos.TOP_CENTER
            this.scopeLabel.styleClass.add("log-scope")
            this.scopeLabel.minWidth = USE_PREF_SIZE
            this.scopeLabel.maxWidth = USE_PREF_SIZE
            this.scopeLabel.tooltip = Tooltip("点击按该分支筛选")
            this.scopeLabel.setOnMouseClicked {
                val scope = this.item?.scope ?: return@setOnMouseClicked
                this@LogPanel.filterByScope(scope)
            }
            this.messageLabel.styleClass.add("log-message")
            this.messageLabel.isWrapText = true
            val fixedWidth = 58.0 + 16.0 + 6.0 * 3 + 20.0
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
            if (item.level == LogLevel.SPACER) {
                this.text = null
                this.graphic = null
                this.prefHeight = 8.0
                return
            }
            if (item.level == LogLevel.DIVIDER) {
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
            this.timeLabel.text = item.time.format(this@LogPanel.timeFormatter)
            this.levelLabel.text = this@LogPanel.levelIcon(item.level)
            this.levelLabel.styleClass.removeAll(
                listOf(
                    "log-level-info",
                    "log-level-success",
                    "log-level-warning",
                    "log-level-error"
                )
            )
            this.levelLabel.styleClass.add("log-level-${item.level.name.lowercase()}")
            if (item.scope == null) {
                this.scopeLabel.text = null
                this.scopeLabel.isVisible = false
                this.scopeLabel.isManaged = false
            } else {
                this.scopeLabel.text = item.scope
                this.scopeLabel.isVisible = true
                this.scopeLabel.isManaged = true
            }
            this.messageLabel.text = item.message
            this.graphic = this.box
        }
    }

    companion object {
        private const val MAX_ENTRIES = 5000
        private val FILE_NAME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        private val DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}
