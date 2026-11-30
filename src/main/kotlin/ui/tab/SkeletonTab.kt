package ui.tab

import javafx.animation.Interpolator
import javafx.animation.KeyFrame
import javafx.animation.KeyValue
import javafx.animation.Timeline
import javafx.application.Platform
import javafx.concurrent.Task
import javafx.concurrent.Worker
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.geometry.Side
import javafx.scene.Node
import javafx.scene.control.*
import javafx.scene.layout.*
import javafx.scene.paint.Color
import javafx.scene.paint.CycleMethod
import javafx.scene.paint.LinearGradient
import javafx.scene.paint.Stop
import javafx.scene.shape.Rectangle
import javafx.scene.text.TextAlignment
import javafx.util.Duration
import ui.*
import util.stripTerminalControl
import java.nio.charset.StandardCharsets
import java.text.DecimalFormat
import java.time.LocalTime
import kotlin.math.abs

@Suppress("SameParameterValue")
abstract class SkeletonTab(
    private val showProcessConsole: Boolean,
    private val showProperties: Boolean = false
) : VBox() {
    protected val leftBox = VBox(8.0)
    protected val rightBox = VBox(8.0)
    private val progressBar = ProgressBar()
    private val progressBarLabel = Label()
    private var progressAnimation: Timeline? = null
    private var progressMax: Int = 0
    private val progressShimmer = Rectangle()
    private var progressShimmerAnimation: Timeline? = null
    private val splitPane = SplitPane()
    private val proceeding = Label()
    private val statusDot = Region()
    private val elapsedLabel = Label()
    private var elapsedTimer: Timeline? = null
    private var elapsedStartNanos = 0L
    private val detailLogPanel = LogPanel()
    private val processConsole = ProcessConsole()
    protected val propertiesPanel = PropertiesPanel()
    private val logTabs = TabPane()
    private val contentStack = StackPane()
    private val loadingOverlay = StackPane()
    private val loadingLabel = Label()
    private val loadingProgress = ProgressIndicator()
    private val loadingRetryButton = Button("重试")

    init {
        this.leftBox.padding = Insets(12.0, 10.0, 12.0, 12.0)
        this.rightBox.padding = Insets(12.0, 12.0, 12.0, 10.0)
        this.leftBox.styleClass.add("sidebar")
        this.rightBox.styleClass.add("content-pane")
        this.splitPane.items.addAll(this.leftBox, this.rightBox)
        this.setDividerPosition(0.35)
        this.splitPane.maxWidth = Double.MAX_VALUE
        this.splitPane.maxHeight = Double.MAX_VALUE
        this.contentStack.children.add(this.splitPane)
        this.contentStack.maxWidth = Double.MAX_VALUE
        this.contentStack.maxHeight = Double.MAX_VALUE
        setVgrow(this.contentStack, Priority.ALWAYS)
        this.children.add(this.contentStack)
        this.addLoadingOverlay()
        this.addLogTabs()
    }

    private fun addLogTabs() {
        if (!this.showProcessConsole && !this.showProperties) {
            this.rightBox.children.add(this.detailLogPanel)
            setVgrow(this.detailLogPanel, Priority.ALWAYS)
            return
        }
        this.logTabs.styleClass.add("log-tab-pane")
        this.logTabs.styleClass.add("log-tab-pane-bottom")
        this.logTabs.side = Side.BOTTOM
        this.logTabs.tabClosingPolicy = TabPane.TabClosingPolicy.UNAVAILABLE
        this.logTabs.tabDragPolicy = TabPane.TabDragPolicy.FIXED
        this.logTabs.tabs.add(Tab("详细信息", this.detailLogPanel))
        if (this.showProcessConsole) {
            this.logTabs.tabs.add(Tab("控制台", this.processConsole))
        }
        if (this.showProperties) {
            this.logTabs.tabs.add(Tab("属性", this.propertiesPanel))
        }
        this.logTabs.maxWidth = Double.MAX_VALUE
        this.logTabs.maxHeight = Double.MAX_VALUE
        this.rightBox.children.add(this.logTabs)
        setVgrow(this.logTabs, Priority.ALWAYS)
    }

    private fun addLoadingOverlay() {
        this.loadingOverlay.styleClass.add("loading-overlay")
        this.loadingOverlay.alignment = Pos.CENTER
        this.loadingOverlay.isPickOnBounds = true
        this.loadingOverlay.maxWidth = Double.MAX_VALUE
        this.loadingOverlay.maxHeight = Double.MAX_VALUE
        this.loadingOverlay.isVisible = false

        this.loadingProgress.progress = -1.0
        this.loadingProgress.prefWidth = 42.0
        this.loadingProgress.prefHeight = 42.0
        this.loadingProgress.maxWidth = 42.0
        this.loadingProgress.maxHeight = 42.0

        this.loadingLabel.styleClass.add("loading-label")
        this.loadingLabel.isWrapText = true
        this.loadingLabel.textAlignment = TextAlignment.CENTER
        this.loadingLabel.maxWidth = 320.0

        this.loadingRetryButton.styleClass.add("loading-retry")
        this.loadingRetryButton.isVisible = false
        this.loadingRetryButton.isManaged = false

        val card = VBox(12.0)
        card.styleClass.add("loading-card")
        card.alignment = Pos.CENTER
        card.maxWidth = USE_PREF_SIZE
        card.maxHeight = USE_PREF_SIZE
        card.children.addAll(this.loadingProgress, this.loadingLabel, this.loadingRetryButton)

        this.loadingOverlay.children.add(card)
        this.contentStack.children.add(this.loadingOverlay)
    }

    protected fun showLoadingOverlay(message: String) {
        this.loadingLabel.text = message
        this.loadingProgress.isVisible = true
        this.loadingProgress.isManaged = true
        this.loadingRetryButton.isVisible = false
        this.loadingRetryButton.isManaged = false
        this.loadingRetryButton.onAction = null
        this.loadingOverlay.isVisible = true
        this.loadingOverlay.toFront()
    }

    protected fun showLoadingOverlayError(message: String, retry: () -> Unit) {
        this.loadingLabel.text = message
        this.loadingProgress.isVisible = false
        this.loadingProgress.isManaged = false
        this.loadingRetryButton.isVisible = true
        this.loadingRetryButton.isManaged = true
        this.loadingRetryButton.onAction = { retry() }
        this.loadingOverlay.isVisible = true
        this.loadingOverlay.toFront()
    }

    protected fun hideLoadingOverlay() {
        this.loadingOverlay.isVisible = false
    }

    protected fun addCurrentProceed() {
        this.proceeding.maxWidth = Double.MAX_VALUE
        this.proceeding.styleClass.add("status-label")
        this.proceeding.textOverrun = OverrunStyle.ELLIPSIS
        this.statusDot.styleClass.addAll("status-dot", "status-dot-ready")
        this.statusDot.minWidth = 8.0
        this.statusDot.minHeight = 8.0
        this.statusDot.prefWidth = 8.0
        this.statusDot.prefHeight = 8.0
        this.statusDot.maxWidth = 8.0
        this.statusDot.maxHeight = 8.0
        this.elapsedLabel.styleClass.add("status-elapsed")
        val bar = HBox(6.0)
        bar.alignment = Pos.CENTER_LEFT
        bar.styleClass.add("status-bar")
        bar.maxWidth = Double.MAX_VALUE
        bar.children.addAll(this.statusDot, this.proceeding, this.elapsedLabel)
        HBox.setHgrow(this.proceeding, Priority.ALWAYS)
        this.rightBox.children.add(bar)
    }

    private fun setStatusDotState(state: String) {
        for (name in listOf(
            "status-dot-ready",
            "status-dot-running",
            "status-dot-stopping",
            "status-dot-completed",
            "status-dot-failed"
        )) {
            this.statusDot.styleClass.remove(name)
        }
        this.statusDot.styleClass.add("status-dot-$state")
    }

    protected fun markStatusRunning() {
        this.setStatusDotState("running")
        if (this.elapsedTimer == null) {
            this.startElapsedTimer()
        }
    }

    protected fun markStatusStopping() {
        this.setStatusDotState("stopping")
        this.stopElapsedTimer()
    }

    protected fun markStatusCompleted() {
        this.setStatusDotState("completed")
        this.stopElapsedTimer()
    }

    protected fun markStatusFailed() {
        this.setStatusDotState("failed")
        this.stopElapsedTimer()
    }

    private fun startElapsedTimer() {
        this.stopElapsedTimer()
        this.elapsedStartNanos = System.nanoTime()
        this.elapsedLabel.text = "00:00"
        this.elapsedTimer = Timeline(
            KeyFrame(
                Duration.seconds(1.0),
                {
                    val seconds = (System.nanoTime() - this.elapsedStartNanos) / 1_000_000_000L
                    this.elapsedLabel.text = String.format("%02d:%02d", seconds / 60, seconds % 60)
                }
            )
        ).apply {
            this.cycleCount = Timeline.INDEFINITE
            this.play()
        }
    }

    private fun stopElapsedTimer() {
        this.elapsedTimer?.stop()
        this.elapsedTimer = null
    }

    protected fun addProgressBar(title: String) {
        val titleLabel = Label(title)
        titleLabel.styleClass.add("progress-title")
        titleLabel.maxWidth = Double.MAX_VALUE
        this.progressShimmer.isVisible = false
        this.progressShimmer.heightProperty().bind(this.progressBar.heightProperty())
        this.progressShimmer.fill = LinearGradient(
            0.0, 0.0, 1.0, 0.0, true, CycleMethod.NO_CYCLE,
            Stop(0.0, Color.TRANSPARENT),
            Stop(0.5, Color.rgb(255, 255, 255, 0.35)),
            Stop(1.0, Color.TRANSPARENT)
        )
        val shimmerPane = Pane()
        shimmerPane.isMouseTransparent = true
        shimmerPane.prefWidthProperty().bind(this.progressBar.widthProperty())
        shimmerPane.prefHeightProperty().bind(this.progressBar.heightProperty())
        shimmerPane.maxWidth = Double.MAX_VALUE
        shimmerPane.maxHeight = Double.MAX_VALUE
        val shimmerClip = Rectangle()
        shimmerClip.widthProperty().bind(
            this.progressBar.widthProperty().multiply(this.progressBar.progressProperty())
        )
        shimmerClip.heightProperty().bind(this.progressBar.heightProperty())
        shimmerClip.arcWidth = 12.0
        shimmerClip.arcHeight = 12.0
        shimmerPane.clip = shimmerClip
        shimmerPane.children.add(this.progressShimmer)
        val stack = StackPane(this.progressBar, shimmerPane, this.progressBarLabel)
        stack.alignment = Pos.CENTER
        stack.maxWidth = Double.MAX_VALUE
        this.progressBar.maxWidth = Double.MAX_VALUE
        this.progressBar.prefHeight = 20.0
        this.progressBarLabel.styleClass.add("progress-label")
        val box = VBox(3.0)
        box.maxWidth = Double.MAX_VALUE
        box.children.addAll(titleLabel, stack)
        this.leftBox.children.add(box)
        this.progressBar.progressProperty().addListener { _, _, newValue ->
            this.updateProgressLabel(newValue.toDouble(), this.progressMax)
        }
        this.setProgress(0.0, 0)
    }

    protected fun setProgressAnimationActive(active: Boolean) {
        if (active) {
            this.startProgressShimmer()
        } else {
            this.stopProgressShimmer()
        }
    }

    private fun startProgressShimmer() {
        this.stopProgressShimmer()
        val stripeWidth = 90.0
        this.progressShimmer.width = stripeWidth
        this.progressShimmer.isVisible = true
        val start = -stripeWidth
        val end = this.progressBar.width + stripeWidth
        this.progressShimmerAnimation = Timeline(
            KeyFrame(Duration.ZERO, KeyValue(this.progressShimmer.translateXProperty(), start)),
            KeyFrame(
                Duration.millis(1100.0),
                KeyValue(this.progressShimmer.translateXProperty(), end, Interpolator.LINEAR)
            )
        ).apply {
            this.cycleCount = Timeline.INDEFINITE
            this.play()
        }
    }

    private fun stopProgressShimmer() {
        this.progressShimmerAnimation?.stop()
        this.progressShimmerAnimation = null
        this.progressShimmer.isVisible = false
    }

    protected fun Button.setDangerStyle(danger: Boolean) {
        this.styleClass.remove("primary-button")
        this.styleClass.remove("danger-button")
        this.styleClass.add(if (danger) "danger-button" else "primary-button")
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

    fun reloadBranches() {
        this.onFileChooserUpdate()
    }

    protected open fun onFileChooserUpdate() {
    }

    protected fun logMessage(
        message: String,
        severity: LogSeverity = LogSeverity.INFO,
        scope: String? = null,
        type: LogEntryType = LogEntryType.NORMAL
    ) {
        val entry = LogEntry(LocalTime.now(), severity, scope, message, type)
        if (Platform.isFxApplicationThread()) {
            this.detailLogPanel.append(entry)
        } else {
            Platform.runLater {
                this.detailLogPanel.append(entry)
            }
        }
    }

    protected fun logMessageLater(
        message: String,
        severity: LogSeverity = LogSeverity.INFO,
        scope: String? = null,
        type: LogEntryType = LogEntryType.NORMAL
    ) {
        val entry = LogEntry(LocalTime.now(), severity, scope, message, type)
        Platform.runLater {
            this.detailLogPanel.append(entry)
        }
    }

    protected fun logProcessLineLater(message: String) {
        if (!this.showProcessConsole) {
            this.logMessageLater(message.stripTerminalControl())
            return
        }
        Platform.runLater {
            this.processConsole.appendLine(message)
        }
    }

    protected fun attachConsole(process: Process) {
        if (!this.showProcessConsole) {
            return
        }
        Platform.runLater {
            this.processConsole.setCommandHandler { command ->
                this.writeProcessCommand(process, command)
            }
        }
    }

    protected fun detachConsole() {
        if (!this.showProcessConsole) {
            return
        }
        Platform.runLater {
            this.processConsole.setCommandHandler(null)
        }
    }

    private fun writeProcessCommand(process: Process, command: String): Boolean {
        return process.isAlive && try {
            process.outputStream.write((command + "\n").toByteArray(StandardCharsets.UTF_8))
            process.outputStream.flush()
            true
        } catch (_: Exception) {
            false
        }
    }

    protected fun logSuccess(message: String, scope: String? = null) {
        this.logMessage(message, LogSeverity.SUCCESS, scope)
    }

    protected fun logWarning(message: String, scope: String? = null) {
        this.logMessage(message, LogSeverity.WARNING, scope)
    }

    protected fun logError(message: String, scope: String? = null) {
        this.logMessage(message, LogSeverity.ERROR, scope)
    }

    protected fun logDividingLineLater() {
        val entry = LogEntry(
            LocalTime.now(),
            LogSeverity.INFO,
            null,
            "",
            LogEntryType.DIVIDER
        )
        Platform.runLater {
            this.detailLogPanel.append(entry)
            if (this.showProcessConsole) {
                this.processConsole.appendDivider()
            }
        }
    }

    protected fun scrollLogsToLatest() {
        this.detailLogPanel.scrollToLatest()
        if (this.showProcessConsole) {
            this.processConsole.scrollToLatest()
        }
    }

    protected fun logEmptyMessage() {
        val entry = LogEntry(
            LocalTime.now(),
            LogSeverity.INFO,
            null,
            "",
            LogEntryType.SPACER
        )
        if (Platform.isFxApplicationThread()) {
            this.detailLogPanel.append(entry)
            if (this.showProcessConsole) {
                this.processConsole.appendBlank()
            }
        } else {
            Platform.runLater {
                this.detailLogPanel.append(entry)
                if (this.showProcessConsole) {
                    this.processConsole.appendBlank()
                }
            }
        }
    }

    protected fun setProgress(progress: Double, max: Int) {
        this.progressMax = max
        this.progressAnimation?.stop()
        this.progressAnimation = null
        val target = progress.coerceIn(0.0, 1.0)
        if (max == 0 || target <= 0.0) {
            this.progressBar.progress = 0.0
            this.updateProgressLabel(0.0, max)
            return
        }
        if (abs(this.progressBar.progress - target) < 0.001) {
            this.progressBar.progress = target
            this.updateProgressLabel(target, max)
            return
        }
        this.progressAnimation = Timeline(
            KeyFrame(
                Duration.millis(260.0),
                KeyValue(this.progressBar.progressProperty(), target, Interpolator.EASE_OUT)
            )
        ).apply {
            this.play()
        }
    }

    private fun updateProgressLabel(progress: Double, max: Int) {
        if (max == 0) {
            this.progressBarLabel.text = "0%"
        } else {
            this.progressBarLabel.text = "${FORMATTER.format(100 * progress)}% [${(progress * max).toInt()}/$max]"
        }
    }

    protected fun startWorker(task: Task<*>, name: String) {
        Thread(task, name).apply {
            this.isDaemon = true
        }.start()
    }

    protected fun Task<Unit>.addFinishedListener(listener: (Worker.State) -> Unit) {
        this.stateProperty().addListener { _, _, newValue ->
            when (newValue) {
                Worker.State.SUCCEEDED -> {
                    Platform.runLater { this@SkeletonTab.markStatusCompleted() }
                    listener(newValue)
                }

                Worker.State.FAILED -> {
                    Platform.runLater { this@SkeletonTab.markStatusFailed() }
                    listener(newValue)
                }

                Worker.State.CANCELLED -> {
                    Platform.runLater { this@SkeletonTab.markStatusStopping() }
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
