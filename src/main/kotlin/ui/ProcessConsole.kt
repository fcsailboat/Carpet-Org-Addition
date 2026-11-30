package ui

import javafx.beans.binding.Bindings
import javafx.collections.FXCollections
import javafx.collections.ObservableList
import javafx.geometry.Orientation
import javafx.geometry.Pos
import javafx.scene.control.*
import javafx.scene.input.Clipboard
import javafx.scene.input.ClipboardContent
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import javafx.scene.paint.Color
import javafx.scene.text.Font
import javafx.scene.text.FontWeight
import javafx.scene.text.Text
import javafx.scene.text.TextFlow

class ProcessConsole : VBox(6.0) {
    private val lines: ObservableList<ConsoleLine> = FXCollections.observableArrayList()
    private val listView = ListView(this.lines)
    private val autoWrap = ToggleButton("自动换行")
    private val follow = ToggleButton("跟随")
    private val placeholder = Label("暂无进程输出")
    private val inputField = TextField()
    private var commandHandler: ((String) -> Boolean)? = null

    init {
        this.styleClass.add("process-console")
        this.maxWidth = Double.MAX_VALUE
        this.maxHeight = Double.MAX_VALUE
        val toolbar = this.buildToolbar()
        this.buildList()
        this.buildCommandInput()
        this.children.addAll(toolbar, this.listView, this.inputField)
        setVgrow(this.listView, Priority.ALWAYS)
    }

    private fun buildToolbar(): HBox {
        this.autoWrap.styleClass.add("log-toggle")
        this.autoWrap.tooltip = Tooltip("切换进程输出自动换行")
        this.autoWrap.selectedProperty().addListener { _, _, _ ->
            this.listView.fixedCellSize = if (this.autoWrap.isSelected) -1.0 else 24.0
            this.listView.refresh()
        }

        this.follow.isSelected = true
        this.follow.styleClass.add("log-toggle")
        this.follow.tooltip = Tooltip("新输出自动滚动到底部")

        val bottom = Button("↓")
        bottom.styleClass.add("log-button")
        bottom.tooltip = Tooltip("回到底部并继续跟随")
        bottom.setOnAction {
            this.follow.isSelected = true
            this.scrollToBottom()
        }

        val copy = Button("复制")
        copy.styleClass.add("log-button")
        copy.tooltip = Tooltip("复制全部进程输出")
        copy.setOnAction { this.copyAll() }

        val clear = Button("清空")
        clear.styleClass.add("log-button")
        clear.tooltip = Tooltip("清空进程输出")
        clear.setOnAction { this.clear() }

        val toolbar = HBox(6.0, this.autoWrap, this.follow, bottom, copy, clear)
        toolbar.alignment = Pos.CENTER_LEFT
        toolbar.styleClass.add("process-console-toolbar")
        toolbar.maxWidth = Double.MAX_VALUE
        return toolbar
    }

    private fun buildList() {
        this.listView.styleClass.add("process-console-list")
        this.listView.maxWidth = Double.MAX_VALUE
        this.listView.maxHeight = Double.MAX_VALUE
        this.listView.fixedCellSize = 24.0
        this.placeholder.styleClass.add("log-placeholder")
        this.placeholder.maxWidth = Double.MAX_VALUE
        this.placeholder.alignment = Pos.CENTER
        this.listView.placeholder = this.placeholder
        this.listView.setOnScroll { event ->
            if (this.follow.isSelected && event.deltaY < 0.0) {
                this.follow.isSelected = false
            }
        }
        this.listView.skinProperty().addListener { _, _, _ ->
            this.listView.lookupAll(".scroll-bar")
                .filterIsInstance<ScrollBar>()
                .firstOrNull { it.orientation == Orientation.VERTICAL }
                ?.let { scrollBar ->
                    scrollBar.setOnMousePressed { this.follow.isSelected = false }
                    scrollBar.setOnMouseDragged { this.follow.isSelected = false }
                }
        }
        this.listView.cellFactory = {
            object : ListCell<ConsoleLine>() {
                override fun updateItem(item: ConsoleLine?, empty: Boolean) {
                    super.updateItem(item, empty)
                    if (empty || item == null) {
                        this.text = null
                        this.graphic = null
                    } else {
                        this.text = null
                        this.graphic = if (this@ProcessConsole.autoWrap.isSelected) {
                            this.toTextFlow(item)
                        } else {
                            this.toLineGraphic(item)
                        }
                    }
                }

                private fun toTextFlow(line: ConsoleLine): TextFlow {
                    val flow = TextFlow()
                    flow.prefWidthProperty().bind(Bindings.max(0.0, this.widthProperty().subtract(12.0)))
                    flow.maxWidthProperty().bind(Bindings.max(0.0, this.widthProperty().subtract(12.0)))
                    if (line.segments.isEmpty()) {
                        flow.children.add(Text(" "))
                        return flow
                    }
                    for ((str, color, bold) in line.segments) {
                        flow.children.add(this.createText(str, color, bold))
                    }
                    return flow
                }

                private fun toLineGraphic(line: ConsoleLine): HBox {
                    val flow = HBox()
                    flow.alignment = Pos.CENTER_LEFT
                    if (line.segments.isEmpty()) {
                        flow.children.add(Text(" "))
                        return flow
                    }
                    for ((str, color, bold) in line.segments) {
                        flow.children.add(this.createText(str, color, bold))
                    }
                    return flow
                }

                private fun createText(str: String, color: Color, bold: Boolean): Text {
                    val text = Text(str)
                    text.fill = color
                    text.font = Font.font(
                        Font.getDefault().family,
                        if (bold) FontWeight.BOLD else FontWeight.NORMAL,
                        13.0
                    )
                    return text
                }
            }
        }
    }

    private fun buildCommandInput() {
        this.inputField.promptText = "当前没有可接收命令的进程"
        this.inputField.isDisable = true
        this.inputField.styleClass.add("console-input")
        this.inputField.maxWidth = Double.MAX_VALUE
        this.inputField.setOnAction {
            val command = this.inputField.text.trim()
            if (command.isEmpty()) {
                return@setOnAction
            }
            val handler = this.commandHandler
            if (handler == null) {
                this.addSystemLine("没有正在运行的进程。", Color.web("#c42b1c"))
                return@setOnAction
            }
            if (handler(command)) {
                this.addLine(
                    listOf(ConsoleSegment("> $command", Color.web("#005fb8"), true))
                )
                this.inputField.clear()
            } else {
                this.addSystemLine("命令发送失败：进程已经结束。", Color.web("#c42b1c"))
            }
        }
    }

    fun setCommandHandler(handler: ((String) -> Boolean)?) {
        this.commandHandler = handler
        this.inputField.isDisable = handler == null
        this.inputField.promptText = if (handler == null) {
            "当前没有可接收命令的进程"
        } else {
            "输入命令，回车发送"
        }
        if (handler == null) {
            this.inputField.clear()
        }
    }

    private fun addSystemLine(message: String, color: Color) {
        this.addLine(listOf(ConsoleSegment(message, color)))
    }

    fun appendLine(raw: String) {
        this.addLine(AnsiParser.parse(raw))
    }

    fun appendDivider() {
        this.addLine(
            listOf(ConsoleSegment("-".repeat(80), Color.web("#9aa7b5")))
        )
    }

    fun appendBlank() {
        this.addLine(emptyList())
    }

    fun clear() {
        this.lines.clear()
    }

    fun scrollToLatest() {
        this.follow.isSelected = true
        this.scrollToBottom()
    }

    private fun addLine(line: List<ConsoleSegment>) {
        if (this.lines.size >= MAX_LINES) {
            this.lines.removeAt(0)
        }
        this.lines.add(ConsoleLine(line))
        if (this.follow.isSelected) {
            this.scrollToBottom()
        }
    }

    private fun scrollToBottom() {
        if (this.lines.isNotEmpty()) {
            this.listView.scrollTo(this.lines.size - 1)
        }
    }

    private fun copyAll() {
        val text = this.plainText()
        if (text.isBlank()) {
            return
        }
        val content = ClipboardContent()
        content.putString(text)
        Clipboard.getSystemClipboard().setContent(content)
    }

    private fun plainText(): String {
        return this.lines.joinToString("\n") { line -> line.plainText() }
    }

    private data class ConsoleLine(val segments: List<ConsoleSegment>) {
        fun plainText(): String = this.segments.joinToString("") { it.text }
    }

    private data class ConsoleSegment(
        val text: String,
        val color: Color,
        val bold: Boolean = false
    )

    private object AnsiParser {
        private val CSI = Regex("\u001B\\[[0-?]*[ -/]*[@-~]")
        private val SGR = Regex("\u001B\\[([0-9;]*)m")
        private val DEFAULT_COLOR = Color.web("#1b1b1b")

        private val COLORS = listOf(
            Color.web("#3f3f3f"),
            Color.web("#c42b1c"),
            Color.web("#2e9b5b"),
            Color.web("#b26a00"),
            Color.web("#005fb8"),
            Color.web("#8b5cf6"),
            Color.web("#0f7c8a"),
            Color.web("#6b7280")
        )
        private val BRIGHT_COLORS = listOf(
            Color.web("#1b1b1b"),
            Color.web("#e5484d"),
            Color.web("#36a269"),
            Color.web("#d18b00"),
            Color.web("#2f7ed8"),
            Color.web("#a855f7"),
            Color.web("#14b8a6"),
            Color.web("#9aa7b5")
        )

        fun parse(raw: String): List<ConsoleSegment> {
            val text = CSI.replace(raw) { match ->
                if (match.value.endsWith("m")) match.value else ""
            }
                .replace("\r", "")
                .filter { it == '\t' || it == '\u001B' || it.code >= 0x20 }
            val segments = ArrayList<ConsoleSegment>()
            var last = 0
            var color = DEFAULT_COLOR
            var bold = false

            for (match in SGR.findAll(text)) {
                if (match.range.first > last) {
                    segments.add(ConsoleSegment(text.substring(last, match.range.first), color, bold))
                }
                val parameters = match.groupValues[1]
                    .split(";")
                    .filter { it.isNotEmpty() }
                    .map { it.toIntOrNull() ?: 0 }
                if (parameters.isEmpty()) {
                    color = DEFAULT_COLOR
                    bold = false
                } else {
                    var index = 0
                    while (index < parameters.size) {
                        when (val code = parameters[index]) {
                            0 -> {
                                color = DEFAULT_COLOR
                                bold = false
                            }

                            1 -> bold = true
                            22 -> bold = false
                            39 -> color = DEFAULT_COLOR
                            in 30..37 -> color = COLORS[code - 30]
                            in 90..97 -> color = BRIGHT_COLORS[code - 90]
                            38 -> {
                                val extended = parseExtendedColor(parameters, index + 1)
                                if (extended != null) {
                                    color = extended.first
                                    index = extended.second
                                }
                            }
                        }
                        index++
                    }
                }
                last = match.range.last + 1
            }
            if (last < text.length) {
                segments.add(ConsoleSegment(text.substring(last), color, bold))
            }
            return segments
        }

        private fun parseExtendedColor(parameters: List<Int>, start: Int): Pair<Color, Int>? {
            if (start + 1 >= parameters.size) {
                return null
            }
            return when (parameters[start]) {
                5 -> {
                    val value = parameters[start + 1]
                    ansi256(value)?.let { it to start + 1 }
                }

                2 -> {
                    if (start + 3 >= parameters.size) {
                        null
                    } else {
                        val red = parameters[start + 1].coerceIn(0, 255)
                        val green = parameters[start + 2].coerceIn(0, 255)
                        val blue = parameters[start + 3].coerceIn(0, 255)
                        Color.rgb(red, green, blue) to start + 3
                    }
                }

                else -> null
            }
        }

        private fun ansi256(value: Int): Color? {
            if (value !in 0..255) {
                return null
            }
            if (value < 8) {
                return COLORS[value]
            }
            if (value < 16) {
                return BRIGHT_COLORS[value - 8]
            }
            if (value < 232) {
                val index = value - 16
                val red = index / 36
                val green = (index % 36) / 6
                val blue = index % 6
                fun component(part: Int): Int = if (part == 0) 0 else 55 + part * 40
                return Color.rgb(component(red), component(green), component(blue))
            }
            val gray = 8 + (value - 232) * 10
            return Color.rgb(gray, gray, gray)
        }
    }

    companion object {
        private const val MAX_LINES = 5000
    }
}
