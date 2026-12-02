package ui

import Publisher
import config.AppConfiguration
import javafx.application.Application
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.Scene
import javafx.scene.control.*
import javafx.scene.image.Image
import javafx.scene.layout.Priority
import javafx.scene.layout.StackPane
import javafx.scene.layout.VBox
import javafx.scene.layout.VBox.setVgrow
import javafx.scene.text.Font
import javafx.stage.Stage
import ui.settings.SettingsDialog
import ui.tab.BuildTab
import ui.tab.MergeBranchTab
import ui.tab.PublishTab
import ui.tab.PushTab

class MainScreen : Application() {
    private var buildTab: BuildTab? = null
    private var mergeTab: MergeBranchTab? = null
    private var pushTab: PushTab? = null
    private var publishTab: PublishTab? = null
    private var closeConfirmed = false

    override fun start(stage: Stage) {
        val root = VBox()
        this.applyFontProfile(root)
        this.addTabPane(root, stage)
        this.installCloseConfirmation(stage)
        val scene = Scene(root, 1040.0, 720.0)
        stage.title = "Publisher"
        stage.scene = scene
        this.loadStylesheet(scene)
        this.loadIcons(stage)
        stage.show()
        stage.centerOnScreen()
        Publisher.LOGGER.info("Publisher UI started")
    }

    override fun stop() {
        Publisher.LOGGER.info("Stopping Publisher")
        this.buildTab?.requestStop()
        this.mergeTab?.requestStop()
        this.pushTab?.requestStop()
        this.publishTab?.requestStop()
        this.mergeTab?.close()
    }

    private fun installCloseConfirmation(stage: Stage) {
        stage.setOnCloseRequest { event ->
            if (this.closeConfirmed || !this.hasRunningTasks()) {
                return@setOnCloseRequest
            }
            event.consume()
            val alert = Alert(Alert.AlertType.CONFIRMATION)
            alert.title = "退出 Publisher"
            alert.headerText = "有任务正在运行"
            alert.contentText = "退出会中断当前任务，任务可能停在中间状态。确定退出吗？"
            alert.initOwner(stage)
            DialogStyler.apply(alert)
            val result = alert.showAndWait().orElse(null)
            if (result == ButtonType.OK) {
                this.closeConfirmed = true
                stage.close()
            }
        }
    }

    private fun hasRunningTasks(): Boolean {
        return this.buildTab?.isBusy() == true ||
                this.mergeTab?.isBusy() == true ||
                this.pushTab?.isBusy() == true ||
                this.publishTab?.isBusy() == true
    }

    private fun openSettings(stage: Stage) {
        Publisher.LOGGER.info("Opening settings dialog")
        val workingDirectory = AppConfiguration.getDefaultWorkingDirectory()
        val selectionVersions = AppConfiguration.getDefaultSelectionVersions()
        val stagingDirectory = AppConfiguration.getStaging()
        val defaultSkipTests = AppConfiguration.getDefaultSkipTests()
        if (!SettingsDialog(stage).showAndWait()) {
            Publisher.LOGGER.info("Settings dialog closed without saving")
            return
        }
        Publisher.LOGGER.info("Settings updated")
        if (defaultSkipTests != AppConfiguration.getDefaultSkipTests()) {
            this.buildTab?.reloadSettings()
        }
        if (stagingDirectory.toPath() != AppConfiguration.getStaging().toPath()) {
            this.publishTab?.reloadStaging()
        }
        val directoryChanged = workingDirectory != AppConfiguration.getDefaultWorkingDirectory()
        val selectionChanged = selectionVersions != AppConfiguration.getDefaultSelectionVersions()
        if (directoryChanged || selectionChanged) {
            this.buildTab?.reloadBranches()
            this.mergeTab?.reloadBranches()
            this.pushTab?.reloadBranches()
        }
    }

    private fun loadIcons(stage: Stage) {
        for (size in listOf(16, 32, 48, 64, 128, 256)) {
            val resource = MainScreen::class.java.getResource("/icons/publisher-$size.png")
            if (resource == null) {
                Publisher.LOGGER.warn("Missing icon: /icons/publisher-$size.png")
                continue
            }
            stage.icons.add(Image(resource.toExternalForm()))
        }
    }

    private fun applyFontProfile(root: VBox) {
        val families = Font.getFamilies()
        root.styleClass.add(
            if ("Noto Sans SC Medium" in families) "ui-font-medium" else "ui-font-fallback"
        )
    }

    private fun loadStylesheet(scene: Scene) {
        val resource = MainScreen::class.java.getResource("/css/style.css")
        if (resource == null) {
            Publisher.LOGGER.error("Failed to load CSS: resource '/css/style.css' not found")
        } else {
            scene.stylesheets.add(resource.toExternalForm())
            Publisher.LOGGER.info("Stylesheet loaded")
        }
    }

    private fun addTabPane(box: VBox, stage: Stage) {
        val tabPane = TabPane()
        tabPane.styleClass.add("main-tab-pane")
        tabPane.maxWidth = Double.MAX_VALUE
        tabPane.maxHeight = Double.MAX_VALUE
        val buildTab = BuildTab()
        this.buildTab = buildTab
        tabPane.tabs.add(Tab("构建", buildTab))
        val publishTab = PublishTab()
        this.publishTab = publishTab
        val publishTabItem = Tab("发布", publishTab)
        tabPane.tabs.add(publishTabItem)
        val mergeTab = MergeBranchTab()
        this.mergeTab = mergeTab
        tabPane.tabs.add(Tab("合并分支", mergeTab))
        val pushTab = PushTab()
        this.pushTab = pushTab
        tabPane.tabs.add(Tab("推送", pushTab))
        tabPane.selectionModel.selectedItemProperty().addListener { _, _, selected ->
            if (selected === publishTabItem) {
                publishTab.prepare()
            }
        }
        tabPane.tabClosingPolicy = TabPane.TabClosingPolicy.UNAVAILABLE
        tabPane.tabDragPolicy = TabPane.TabDragPolicy.FIXED

        val container = StackPane(tabPane)
        container.maxWidth = Double.MAX_VALUE
        val settingsButton = Button("⚙")
        settingsButton.styleClass.add("tab-settings-button")
        settingsButton.tooltip = Tooltip("设置")
        settingsButton.accessibleText = "设置"
        settingsButton.setOnAction { this.openSettings(stage) }
        StackPane.setAlignment(settingsButton, Pos.TOP_RIGHT)
        StackPane.setMargin(settingsButton, Insets(1.0, 8.0, 0.0, 0.0))
        container.children.add(settingsButton)
        setVgrow(container, Priority.ALWAYS)
        box.children.add(container)
    }
}
